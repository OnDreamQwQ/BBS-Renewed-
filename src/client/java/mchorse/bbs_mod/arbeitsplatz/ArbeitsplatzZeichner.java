package mchorse.bbs_mod.arbeitsplatz;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import mchorse.bbs_mod.client.ExportHud;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.WindowRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Vector4f;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;

/**
 * Zeichnet die Oberflaeche eines Arbeitsplatzes in sein eigenes Ziel und liest sie als PNG zurueck.
 *
 * <p>Muster wie {@code ExportHud}/{@code GuiRecordingExport} (Flashbacks HUD-Export): zweiter
 * GuiRenderer mit eigenem Zustand, Fenstergroesse fuer den Durchgang auf die des Ziels gesetzt,
 * Hauptziel ueber {@code SpielRendererLogik.filmpuffer} umgelenkt. Ein Zeichner fuer alle
 * Arbeitsplaetze -- sie kommen nacheinander dran.</p>
 */
public final class ArbeitsplatzZeichner
{
    private static final Vector4f LEER = new Vector4f(0F, 0F, 0F, 1F);

    private static GuiRenderState zustand;
    private static GuiRenderer zeichner;
    private static RenderTarget umgelenkt;
    /** Dauer des letzten Durchgangs je Arbeitsplatz in Mikrosekunden (Messwert fuer die Antwort). */
    static long letzteDauerUs;

    private ArbeitsplatzZeichner()
    {}

    /** Solange nicht null, ist das Hauptziel das des Arbeitsplatzes (SpielRendererLogik.filmpuffer). */
    public static RenderTarget ziel()
    {
        return umgelenkt;
    }

    static void zeichnen(Arbeitsplatz ap)
    {
        Minecraft mc = Minecraft.getInstance();
        long start = System.nanoTime();
        boolean[] gemalt = {false};

        durchgang(ap, mc);

        /* Nano-Flaechen malen im Client-Tick: das Fenster holt sie ein Bild spaeter nach, ein Arbeitsplatz zeichnet
         * nur auf Anfrage (gemessen: erstes Bild ohne Topbar und Statusleiste). Ausserhalb jedes Kontexts abarbeiten
         * -- Flaechen anderer Arbeitsplaetze und des Fensters malen so in ihrem eigenen --, dann noch einmal zeichnen. */
        Arbeitsplaetze.ohne(() -> gemalt[0] = com.mcstudio.nano.NanoFlaeche.tickAbarbeiten());

        if (gemalt[0])
        {
            durchgang(ap, mc);
        }

        letzteDauerUs = (System.nanoTime() - start) / 1000L;
        zuruecklesen(ap, letzteDauerUs);
    }

    private static void durchgang(Arbeitsplatz ap, Minecraft mc)
    {
        if (ap.ziel == null)
        {
            ap.ziel = new TextureTarget("bbs-arbeitsplatz-" + ap.id, ap.breite, ap.hoehe,
                com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, com.mojang.renderpearl.api.GpuFormat.D32_FLOAT);
        }

        if (zeichner == null)
        {
            zustand = new GuiRenderState();
            zeichner = new GuiRenderer(zustand, mc.gameRenderer.featureRenderDispatcher(), List.of());
        }

        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
            ap.ziel.getColorTexture(), LEER, ap.ziel.getDepthTexture(), RenderSystem.DEFAULT_DEPTH_CLEAR_VALUE);

        WindowRenderState fenster = mc.gameRenderer.gameRenderState().windowRenderState;
        int breite = fenster.width, hoehe = fenster.height, skala = fenster.guiScale;
        int[] gespeichert = ExportHud.guiGroesse(new int[] {ap.guiBreite(), ap.guiHoehe(), ap.skala});

        zustand.reset();

        /* Stencil-Picking und 3D-Gizmo zeichnen im Oberflaechen-Durchgang relativ zur Hauptkamera -- die steht nach
         * dem Weltdurchgang wieder auf dem Fenster (gemessen: Stencil leer, kamera = Spielerposition). Fuer den
         * Durchgang auf die Pose des Arbeitsplatzes, danach zurueck. */
        net.minecraft.client.Camera kamera = mc.gameRenderer.mainCamera();
        double[] fensterPose = {kamera.position().x, kamera.position().y, kamera.position().z, kamera.yRot(), kamera.xRot()};
        var stellen = (com.afrobama.bbstools.client.mixin.CameraInvokerMixin) (Object) kamera;

        if (ap.pose != null)
        {
            stellen.bbsRenewed$setPos(ap.pose[0], ap.pose[1], ap.pose[2]);
            stellen.bbsRenewed$setRotation((float) ap.pose[3], (float) ap.pose[4]);
        }

        try
        {
            GuiGraphicsExtractor grafik = new GuiGraphicsExtractor(mc, zustand, ap.mausX, ap.mausY);

            ap.kontext.batcher.setContext(grafik);
            ap.dashboard.context.setTransition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
            com.blenderbridge.actors.ActorLeaseAccess.ui(() ->
            {
                ap.dashboard.renderMenu(ap.kontext, ap.mausX, ap.mausY);
                ap.dashboard.context.render.executeRunnables();

                return true;
            });

            fenster.width = ap.breite;
            fenster.height = ap.hoehe;
            fenster.guiScale = ap.skala;
            umgelenkt = ap.ziel;
            zeichner.render();
        }
        finally
        {
            stellen.bbsRenewed$setPos(fensterPose[0], fensterPose[1], fensterPose[2]);
            stellen.bbsRenewed$setRotation((float) fensterPose[3], (float) fensterPose[4]);
            umgelenkt = null;
            fenster.width = breite;
            fenster.height = hoehe;
            fenster.guiScale = skala;
            ExportHud.guiGroesse(gespeichert);
            zeichner.endFrame();
        }
    }

    /** Asynchron: die Rueckkopie meldet sich per Zaun fruehestens im naechsten Bild. */
    private static void zuruecklesen(Arbeitsplatz ap, long dauerUs)
    {
        if (ap.bildWuensche.isEmpty())
        {
            /* Window lease draws every frame; read back only on request. */
            return;
        }

        List<Arbeitsplatz.Wunsch> wuensche = new ArrayList<>(ap.bildWuensche);
        long weltUs = ArbeitsplatzWelt.letzteDauerUs;

        ap.bildWuensche.clear();
        Screenshot.takeScreenshot(ap.ziel, (NativeImage bild) ->
        {
            try (bild)
            {
                for (Arbeitsplatz.Wunsch w : wuensche)
                {
                    Files.createDirectories(w.datei().getParent());
                    bild.writeToFile(w.datei());
                    w.antwort().complete("{\"ok\":true,\"arbeitsplatz\":\"" + ap.id + "\",\"datei\":\"" + w.datei()
                        + "\",\"breite\":" + bild.getWidth() + ",\"hoehe\":" + bild.getHeight() + ",\"zeichnenUs\":" + dauerUs + ",\"weltUs\":" + weltUs + SchichtShader.fehlerJson(ap.schicht) + "}");
                }
            }
            catch (Exception fehler)
            {
                wuensche.forEach((w) -> w.antwort().completeExceptionally(fehler));
            }
        });
    }

    static void freigeben(Arbeitsplatz ap)
    {
        if (ap.ziel != null)
        {
            ap.ziel.destroyBuffers();
            ap.ziel = null;
        }

        if (ap.welt != null)
        {
            ap.welt.destroyBuffers();
            ap.welt = null;
        }

        if (ap.weltTextur != null)
        {
            ap.weltTextur.delete();
            ap.weltTextur = null;
        }

        ap.bildWuensche.forEach((w) -> w.antwort().completeExceptionally(new IllegalStateException("Arbeitsplatz geschlossen")));
        ap.bildWuensche.clear();
    }
}
