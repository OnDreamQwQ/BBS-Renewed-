package com.davincilink;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.WinDef.HWND;

import java.lang.reflect.Field;
import java.lang.ref.WeakReference;
import java.util.List;

/** Signal secondary-window changes without restarting Resolve or its capture process. */
final class DavinciWindowsPopupFrames
{
    private static WeakReference<DavinciCapture> previous = new WeakReference<>(null);
    private static String windows = "";
    private static final Field CAPTURE = field(DavinciScreen.class, "capture");
    private static final Field PROCESS = field(DavinciProcessFrames.class, "process");

    private DavinciWindowsPopupFrames() {}

    static void changed(Pointer root, List<HWND> stack)
    {
        try
        {
            DavinciCapture capture = (DavinciCapture) CAPTURE.get(DavinciScreen.INSTANCE);
            if (capture == null) return;
            DavinciFrameSource source = DavinciFrameSource.get(capture);
            if (source instanceof DavinciWgcStream.Client stream && source.active)
            {
                String signature = root + ":" + stack;
                if (previous.get() == capture && !windows.equals(signature)) stream.refresh();
                previous = new WeakReference<>(capture);
                windows = signature;
                return;
            }
            if (!(source instanceof DavinciWindowsCapture) || !source.active) return;
            String signature = root + ":" + stack;
            if (previous.get() == capture && !windows.equals(signature))
            {
                Process process = (Process) PROCESS.get(source);
                process.getOutputStream().write(1);
                process.getOutputStream().flush();
            }
            previous = new WeakReference<>(capture);
            windows = signature;
        }
        catch (ReflectiveOperationException | java.io.IOException error)
        {
            throw new IllegalStateException("Cannot refresh Resolve secondary windows", error);
        }
    }

    private static Field field(Class<?> type, String name)
    {
        try { Field field = type.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException error) { throw new ExceptionInInitializerError(error); }
    }
}
