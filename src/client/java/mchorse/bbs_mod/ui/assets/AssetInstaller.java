package mchorse.bbs_mod.ui.assets;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/** Import a complete package off-thread, then atomically publish it to the local model library. */
public final class AssetInstaller
{
    private static final String[] NATIVE = {".bobj", ".bbs.json", ".geo.json", ".obj", ".vox", ".jem"};

    private AssetInstaller() {}

    public static boolean supported(String name)
    {
        String lower = name.toLowerCase(Locale.ROOT);

        for (String extension : NATIVE)
        {
            if (lower.endsWith(extension)) return true;
        }

        return lower.endsWith(".gltf") || lower.endsWith(".glb");
    }

    public static List<String> install(Path models, Path local, AssetEntry entry, AssetSettings settings) throws Exception
    {
        Files.createDirectories(models);
        Path work = Files.createTempDirectory(models.getParent(), ".asset-import-");

        try
        {
            Path content = Files.createDirectory(work.resolve("content"));
            Path input = local;

            if (input == null)
            {
                input = work.resolve(entry.filename().toLowerCase(Locale.ROOT).endsWith(".zip") ? "download.zip" : safe(entry.filename()));
                AssetHttp.download(AssetCatalog.download(entry, settings), input);
            }

            if (Files.isDirectory(input))
            {
                AssetPackageFiles.copyTree(input, content);
            }
            else if (input.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".zip"))
            {
                AssetPackageFiles.extract(input, content);
            }
            else
            {
                if (!supported(input.getFileName().toString())) throw new IOException("Unsupported model file");
                AssetPackageFiles.copyTree(input.toAbsolutePath().getParent(), content);
            }

            List<Path> nativeFolders = modelFolders(content);
            List<Path> gltf;

            try (java.util.stream.Stream<Path> files = Files.walk(content))
            {
                gltf = files.filter(Files::isRegularFile).filter(path ->
                {
                    String name = path.getFileName().toString().toLowerCase(Locale.ROOT);
                    return (name.endsWith(".glb") || name.endsWith(".gltf")) && !nativeFolders.contains(path.getParent());
                }).toList();
            }

            for (Path model : gltf)
            {
                if (gltf.stream().filter(other -> other.getParent().equals(model.getParent())).count() > 1)
                {
                    throw new IOException("Multiple glTF models share a folder; package them in separate model folders");
                }
                convert(model, settings, work);
            }

            List<Path> folders = modelFolders(content);

            if (folders.isEmpty()) throw new IOException("Package contains no supported BBS models");

            String name = safe(entry.title()) + "_" + UUID.randomUUID().toString().substring(0, 8);
            Path target = models.resolve(name);
            List<String> ids = new ArrayList<>();

            for (Path folder : folders)
            {
                String relative = content.relativize(folder).toString().replace('\\', '/');
                ids.add(name + (relative.isEmpty() ? "" : "/" + relative));
            }

            Files.writeString(content.resolve("BBS-ASSET-SOURCE.json"), new Gson().toJson(entry));
            rebaseLinks(content, name);
            Files.move(content, target, StandardCopyOption.ATOMIC_MOVE);

            return ids;
        }
        finally
        {
            AssetPackageFiles.deleteTree(work);
        }
    }

    private static void rebaseLinks(Path root, String namespace) throws IOException
    {
        List<Path> files;
        try (java.util.stream.Stream<Path> walk = Files.walk(root))
        {
            files = walk.filter(Files::isRegularFile).toList();
        }
        for (Path file : files)
        {
            if (!file.getFileName().toString().endsWith(".json") || Files.size(file) > 16L * 1024L * 1024L) continue;
            String text = Files.readString(file);
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("assets:models/([^\\\"\\s]+)").matcher(text);
            StringBuilder result = new StringBuilder();
            boolean changed = false;
            while (matcher.find())
            {
                String suffix = matcher.group(1);
                List<Path> matching = files.stream().filter(path -> root.relativize(path).toString().replace('\\', '/').equals(suffix)
                    || root.relativize(path).toString().replace('\\', '/').endsWith("/" + suffix)).toList();
                if (matching.isEmpty() && suffix.contains("/"))
                {
                    Path relative = file.getParent().resolve(suffix.substring(suffix.indexOf('/') + 1)).normalize();
                    if (relative.startsWith(root) && Files.isRegularFile(relative)) matching = List.of(relative);
                }
                if (matching.size() == 1)
                {
                    String replacement = "assets:models/" + namespace + "/" + root.relativize(matching.get(0)).toString().replace('\\', '/');
                    matcher.appendReplacement(result, java.util.regex.Matcher.quoteReplacement(replacement));
                    changed = true;
                }
                else matcher.appendReplacement(result, java.util.regex.Matcher.quoteReplacement(matcher.group()));
            }
            matcher.appendTail(result);
            if (changed) Files.writeString(file, result.toString());
        }
    }

    private static List<Path> modelFolders(Path root) throws IOException
    {
        try (java.util.stream.Stream<Path> files = Files.walk(root))
        {
            return files.filter(Files::isRegularFile).filter(file ->
            {
                for (String extension : NATIVE)
                {
                    if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(extension)) return true;
                }

                return false;
            }).map(Path::getParent).distinct().sorted().toList();
        }
    }



    private static void convert(Path model, AssetSettings settings, Path work) throws Exception
    {
        if (settings.exporter.isBlank()) throw new IOException("glTF/GLB: choose the BBS exporter ZIP or add-on parent folder in Connections");
        Path script = work.resolve("convert.py");

        try (InputStream source = AssetInstaller.class.getResourceAsStream("/assets/bbs/importers/convert_gltf.py"))
        {
            if (source == null) throw new IOException("Bundled glTF converter is missing");
            Files.copy(source, script, StandardCopyOption.REPLACE_EXISTING);
        }

        ProcessBuilder builder = new ProcessBuilder(settings.blender, "--background", "--factory-startup", "--disable-autoexec",
            "--python-exit-code", "1", "--python", script.toString(), "--", model.toString(), settings.exporter);

        for (String variable : List.of("PYTHONHOME", "PYTHONPATH", "PYTHONEXECUTABLE", "PYTHONSTARTUP", "PYTHONUSERBASE"))
        {
            builder.environment().remove(variable);
        }

        String mise = Path.of(System.getProperty("user.home"), ".local/share/mise").toString();

        for (String variable : List.of("PATH", "LD_LIBRARY_PATH", "LD_PRELOAD"))
        {
            String value = builder.environment().get(variable);
            if (value != null) builder.environment().put(variable, String.join(java.io.File.pathSeparator,
                java.util.Arrays.stream(value.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator)))
                    .filter(part -> !part.startsWith(mise)).toList()));
        }

        Path log = model.getParent().resolve("BBS-CONVERSION.log");
        Process process = builder.redirectErrorStream(true).redirectOutput(log.toFile()).start();

        if (!process.waitFor(Duration.ofMinutes(5).toSeconds(), TimeUnit.SECONDS))
        {
            process.destroyForcibly();
            throw new IOException("Blender conversion exceeded five minutes");
        }

        if (process.exitValue() != 0 || !Files.isRegularFile(model.getParent().resolve("model.bobj")))
        {
            String detail = Files.readString(log);
            throw new IOException("Blender conversion failed: " + detail.substring(Math.max(0, detail.length() - 1200)));
        }
    }

    private static String safe(String name)
    {
        String safe = name.replaceAll("[^A-Za-z0-9_.-]", "_");
        return safe.isBlank() || safe.equals(".") || safe.equals("..") ? "asset" : safe.substring(0, Math.min(90, safe.length()));
    }

}
