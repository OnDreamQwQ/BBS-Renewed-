package mchorse.bbs_mod.arbeitsplatz;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.CompiledRenderPipeline;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.pipeline.ShaderSource;
import com.mojang.renderpearl.api.pipeline.ShaderType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderManager;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shader einer Session-Schicht im gemeinsamen Client. Eine Pipeline, deren Vertex-/Fragment-Shader (oder irgendein
 * Include) die Schicht aendert, wird im Arbeitsplatz dieser Schicht mit den Session-Dateien neu uebersetzt; alle
 * anderen Arbeitsplaetze und das Fenster behalten die Basis-Uebersetzung. Eingehaengt in
 * {@code RenderSystem.getCompiledPipelineNullable} (SchichtPipelineMixin).
 *
 * <p>Nur Shader, die ueber RenderPipelines laufen (assets/NS/shaders/...). Was Code direkt aus dem Klassenpfad liest und
 * in statischen Feldern haelt, teilen sich alle Arbeitsplaetze -- das bleibt eine Ausnahme.</p>
 */
public final class SchichtShader
{
    /** Schicht -> Ressourcenpfad (assets/NS/shaders/...) -> Quelltext */
    private static final Map<String, Map<String, String>> QUELLEN = new ConcurrentHashMap<>();
    /** Schicht -> Fehlermeldung der letzten gescheiterten Uebersetzung (sichtbar in /schicht?tat=liste) */
    public static final Map<String, String> FEHLER = new ConcurrentHashMap<>();
    /** Render-Thread: Schicht -> Pipeline -> eigene Uebersetzung; leer = Pipeline nicht betroffen oder gescheitert */
    private static final Map<String, Map<RenderPipeline, Optional<CompiledRenderPipeline>>> UEBERSETZT = new HashMap<>();

    private SchichtShader()
    {}

    /** Beliebiger Thread: Shader-Dateien einer Schicht setzen (ersetzt einen frueheren Stand). */
    public static void setzen(String schicht, Map<String, String> dateien)
    {
        if (dateien.isEmpty())
        {
            entfernen(schicht);

            return;
        }

        QUELLEN.put(schicht, Map.copyOf(dateien));
        FEHLER.remove(schicht);
        Minecraft.getInstance().execute(() -> schliessen(schicht));
    }

    public static void entfernen(String schicht)
    {
        QUELLEN.remove(schicht);
        FEHLER.remove(schicht);
        Minecraft.getInstance().execute(() -> schliessen(schicht));
    }

    public static Map<String, Integer> liste()
    {
        Map<String, Integer> aus = new HashMap<>();

        QUELLEN.forEach((schicht, dateien) -> aus.put(schicht, dateien.size()));

        return aus;
    }

    /** Render-Thread, aus dem Mixin: die Uebersetzung des aktuellen Arbeitsplatzes oder null = Basis. */
    public static CompiledRenderPipeline fuer(RenderPipeline pipeline)
    {
        if (QUELLEN.isEmpty() || !RenderSystem.isOnRenderThread())
        {
            return null;
        }

        Arbeitsplatz ap = Arbeitsplaetze.aktuell();
        String schicht = ap == null ? null : ap.schicht;
        Map<String, String> dateien = schicht == null ? null : QUELLEN.get(schicht);

        if (dateien == null)
        {
            return null;
        }

        Map<RenderPipeline, Optional<CompiledRenderPipeline>> fertig = UEBERSETZT.computeIfAbsent(schicht, (k) -> new HashMap<>());
        Optional<CompiledRenderPipeline> c = fertig.get(pipeline);

        if (c == null)
        {
            c = Optional.ofNullable(betroffen(pipeline, dateien) ? uebersetzen(schicht, pipeline, dateien) : null);
            fertig.put(pipeline, c);
        }

        return c.orElse(null);
    }

    private static boolean betroffen(RenderPipeline pipeline, Map<String, String> dateien)
    {
        for (String pfad : dateien.keySet())
        {
            if (pfad.contains("/shaders/include/"))
            {
                return true;
            }
        }

        for (Map.Entry<ShaderType, Identifier> e : pipeline.getShaders().entrySet())
        {
            if (dateien.containsKey(pfad(e.getKey().idConverter().idToFile(e.getValue()))))
            {
                return true;
            }
        }

        return false;
    }

    private static CompiledRenderPipeline uebersetzen(String schicht, RenderPipeline pipeline, Map<String, String> dateien)
    {
        ResourceManager rm = Minecraft.getInstance().getResourceManager();
        Map<Identifier, ShaderSource.CachedIncludeSource> includes = new HashMap<>(ShaderManager.listAllIncludes(rm));

        for (Map.Entry<String, String> e : dateien.entrySet())
        {
            Identifier datei = datei(e.getKey());

            if (datei != null && e.getKey().contains("/shaders/include/"))
            {
                Identifier id = ShaderManager.SHADER_INCLUDE_CONVERTER.fileToId(datei);
                ShaderSource.CachedIncludeSource alt = includes.put(id, ShaderSource.CachedIncludeSource.create(id, e.getValue()));

                if (alt != null)
                {
                    alt.close();
                }
            }
        }

        ShaderSource quelle = new ShaderSource()
        {
            @Override
            public String getShader(Identifier id, ShaderType typ)
            {
                Identifier d = typ.idConverter().idToFile(id);
                String eigen = dateien.get(pfad(d));

                return eigen != null ? eigen : lesen(rm.getResource(d));
            }

            @Override
            public CachedIncludeSource getInclude(Identifier id)
            {
                return includes.get(id);
            }

            @Override
            public void close()
            {
                includes.values().forEach(CachedIncludeSource::close);
            }
        };

        String fehler;

        try (quelle)
        {
            /* Ein GLSL-Fehler wirft nicht: PipelineBuilder loggt ihn und liefert Pending.NULL -> finishCompile() null */
            CompiledRenderPipeline c = RenderSystem.getDevice().compilePipeline(pipeline, quelle, Runnable::run).join().finishCompile();

            if (c != null)
            {
                return c;
            }

            fehler = "did not compile, the GLSL error is in the client log under \"Couldn't compile pipeline (" + pipeline.getLocation() + ")\"";
        }
        catch (RuntimeException e)
        {
            fehler = String.valueOf(e);
        }

        /* Laut scheitern: die Session sieht sonst still die Basis-Fassung ihres Shaders */
        FEHLER.merge(schicht, pipeline.getLocation() + ": " + fehler, (a, b) -> a + "; " + b);
        System.err.println("[schicht-shader] " + schicht + " " + pipeline.getLocation() + ": " + fehler);

        return null;
    }

    /** Fuer Antworten des Arbeitsplatzes: {@code ,"shaderFehler":"..."} oder leer. */
    public static String fehlerJson(String schicht)
    {
        String fehler = schicht == null ? null : FEHLER.get(schicht);

        return fehler == null ? "" : ",\"shaderFehler\":" + new com.google.gson.Gson().toJson(fehler);
    }

    private static void schliessen(String schicht)
    {
        Map<RenderPipeline, Optional<CompiledRenderPipeline>> fertig = UEBERSETZT.remove(schicht);

        if (fertig != null)
        {
            fertig.values().forEach((c) -> c.ifPresent(CompiledRenderPipeline::close));
        }
    }

    private static String pfad(Identifier datei)
    {
        return "assets/" + datei.getNamespace() + "/" + datei.getPath();
    }

    /** assets/NS/rest -> NS:rest */
    private static Identifier datei(String pfad)
    {
        String[] teile = pfad.split("/", 3);

        return teile.length == 3 && teile[0].equals("assets") ? Identifier.fromNamespaceAndPath(teile[1], teile[2]) : null;
    }

    private static String lesen(Optional<Resource> resource)
    {
        if (resource.isEmpty())
        {
            return null;
        }

        try (InputStream in = resource.get().open())
        {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch (IOException fehler)
        {
            return null;
        }
    }
}
