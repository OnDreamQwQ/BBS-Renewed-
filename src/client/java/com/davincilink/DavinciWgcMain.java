package com.davincilink;

import com.sun.jna.Memory;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;

import java.io.File;
import java.io.FileDescriptor;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Windows counterpart of the XDamage helper: platform APIs in a separate, existing Java runtime. */
public final class DavinciWgcMain
{
    private DavinciWgcMain() {}

    static Process start(String hwnd, int width, int height) throws IOException
    {
        if (!hwnd.matches("[0-9]+")) throw new IOException("Invalid Resolve HWND: " + hwnd);
        try
        {
            String classpath = System.getProperty("java.class.path");
            for (Class<?> type : new Class<?>[] {DavinciWgcMain.class, com.sun.jna.Native.class, Guid.class})
                classpath += File.pathSeparator + Path.of(type.getProtectionDomain().getCodeSource().getLocation().toURI());
            return new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java.exe").toString(),
                "--enable-native-access=ALL-UNNAMED", "-Xms8m", "-Xmx96m", "-XX:+UseSerialGC", "-cp", classpath,
                DavinciWgcMain.class.getName(), hwnd, Integer.toString(width), Integer.toString(height),
                Long.toString(ProcessHandle.current().pid())).start();
        }
        catch (java.net.URISyntaxException error) { throw new IOException("Cannot locate Windows capture classes", error); }
    }

    public static void main(String[] args) throws Exception
    {
        if (args.length != 4) throw new IllegalArgumentException("Expected HWND WIDTH HEIGHT PARENT_PID");
        HWND window = new HWND(Pointer.createConstant(Long.parseUnsignedLong(args[0])));
        int width = Integer.parseInt(args[1]), height = Integer.parseInt(args[2]);
        if (width <= 0 || height <= 0 || width > 16384 || height > 16384 || !User32.INSTANCE.IsWindow(window))
            throw new IllegalArgumentException("Invalid Resolve capture window or dimensions");
        ProcessHandle parent = ProcessHandle.of(Long.parseLong(args[3])).orElseThrow();
        DavinciWgcPixels.Coordinates.LIB.SetProcessDpiAwarenessContext(Pointer.createConstant(-4));
        DavinciWinrt.check(DavinciWinrt.Runtime.LIB.RoInitialize(1), "RoInitialize");
        try (DavinciWgcPixels pixels = new DavinciWgcPixels(width, height);
             DavinciWinrt itemFactory = DavinciWinrt.factory("Windows.Graphics.Capture.GraphicsCaptureItem", "3628e81b-3cac-4c60-b7f4-23ce0e0c3356");
             DavinciWinrt item = itemFactory.object(3, window, new Guid.GUID("79c3f95b-31f7-4ec2-a464-632ef5d30760"));
             DavinciWinrt poolFactory = DavinciWinrt.factory("Windows.Graphics.Capture.Direct3D11CaptureFramePool", "589b103f-6bbc-5df5-a991-02e28b3b66d5"))
        {
            /* The frame pool covers the native window; Pixels crops to its client area. */
            long size;
            try (Memory dimensions = new Memory(8)) { item.call(7, dimensions); size = dimensions.getLong(0); }
            try (FileOutputStream stream = new FileOutputStream(FileDescriptor.out))
            {
                DavinciWinrtEvent event = new DavinciWinrtEvent();
                DavinciWgcControl control = new DavinciWgcControl(event.ready);
                while (parent.isAlive() && User32.INSTANCE.IsWindow(window))
                {
                    try (DavinciWinrt pool = poolFactory.object(6, pixels.winrt.pointer, 87, 2, size);
                         Memory token = new Memory(8))
                    {
                        pool.call(8, event.pointer, token);
                        DavinciWinrt session = null;
                        try
                        {
                            session = DavinciWgcControl.start(pool, item);
                            while (parent.isAlive() && User32.INSTANCE.IsWindow(window))
                            {
                                event.ready.tryAcquire(1, TimeUnit.SECONDS);
                                event.ready.drainPermits();
                                if (control.refresh()) break; // a closed session needs a fresh frame pool too
                                try (DavinciWinrt frame = pool.object(7))
                                {
                                    if (frame == null) continue;
                                    try { pixels.write(frame, window, stream.getChannel()); }
                                    finally { frame.dispose(); }
                                }
                            }
                        }
                        finally
                        {
                            pool.call(9, token.getLong(0));
                            if (session != null) { session.dispose(); session.close(); }
                            pool.dispose();
                        }
                    }
                }
                java.lang.ref.Reference.reachabilityFence(event);
            }
        }
        finally { DavinciWinrt.Runtime.LIB.RoUninitialize(); }
    }
}
