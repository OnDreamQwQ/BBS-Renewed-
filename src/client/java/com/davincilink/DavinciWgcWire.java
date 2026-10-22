package com.davincilink;

import com.sun.jna.platform.win32.Guid;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashSet;

/** Framed BGRA for a persistent Windows helper: magic, generation, width, height, byte count. */
final class DavinciWgcWire
{
    static final int MAGIC = 0x42475732;
    private DavinciWgcWire() {}

    static Process launch() throws IOException
    {
        try
        {
            LinkedHashSet<String> paths = new LinkedHashSet<>();
            for (Class<?> type : new Class<?>[] {DavinciWgcStreamMain.class, DavinciWgcPixels.class,
                DavinciWgcMain.class, com.sun.jna.Native.class, Guid.class})
                paths.add(Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI()).toString());
            return new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java.exe").toString(),
                "--enable-native-access=ALL-UNNAMED", "-Xms8m", "-Xmx96m", "-XX:+UseSerialGC", "-cp",
                String.join(File.pathSeparator, paths), DavinciWgcStreamMain.class.getName(),
                Long.toString(ProcessHandle.current().pid())).start();
        }
        catch (java.net.URISyntaxException error) { throw new IOException("Cannot locate WGC stream classes", error); }
    }
}
