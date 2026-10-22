package mchorse.bbs_mod.ui.assets;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Bounded package filesystem operations, isolated from catalogue and UI state. */
final class AssetPackageFiles
{
    private AssetPackageFiles() {}

    public static void extract(Path archive, Path target) throws IOException
    {
        long total = 0L;
        int count = 0;
        byte[] buffer = new byte[65536];

        try (ZipInputStream zip = new ZipInputStream(Files.newInputStream(archive)))
        {
            ZipEntry entry;

            while ((entry = zip.getNextEntry()) != null)
            {
                if (++count > 20000) throw new IOException("Archive exceeds 20,000 entries");
                Path path = target.resolve(entry.getName().replace('\\', '/')).normalize();

                if (!path.startsWith(target) || entry.getName().startsWith("/")) throw new IOException("Archive path escapes import folder");
                if (entry.isDirectory())
                {
                    Files.createDirectories(path);
                    continue;
                }

                Files.createDirectories(path.getParent());

                try (java.io.OutputStream output = Files.newOutputStream(path, java.nio.file.StandardOpenOption.CREATE_NEW))
                {
                    int size;

                    while ((size = zip.read(buffer)) != -1)
                    {
                        total += size;
                        if (total > 1024L * 1024L * 1024L) throw new IOException("Extracted package exceeds 1 GiB");
                        output.write(buffer, 0, size);
                    }
                }
            }
        }
    }

    static void copyTree(Path source, Path target) throws IOException
    {
        long total = 0L;
        int count = 0;

        try (java.util.stream.Stream<Path> files = Files.walk(source))
        {
            for (Path path : files.toList())
            {
                if (Files.isSymbolicLink(path)) throw new IOException("Symbolic links are not model package files");
                Path dest = target.resolve(source.relativize(path));
                if (Files.isDirectory(path)) Files.createDirectories(dest);
                else
                {
                    total += Files.size(path);
                    if (++count > 20000 || total > 1024L * 1024L * 1024L) throw new IOException("Local package exceeds import limits");
                    Files.copy(path, dest);
                }
            }
        }
    }

    static void deleteTree(Path root) throws IOException
    {
        try (java.util.stream.Stream<Path> files = Files.walk(root))
        {
            for (Path path : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
        }
    }
}
