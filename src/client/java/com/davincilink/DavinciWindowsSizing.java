package com.davincilink;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.RECT;

/** Request a native-pixel client size once per window/viewport change; respect Qt's minimum size. */
final class DavinciWindowsSizing
{
    private static volatile long requested;
    private static long applied, window;

    private DavinciWindowsSizing() {}

    static void request(int width, int height)
    {
        if (width == 0 && height == 0) { requested = 0L; applied = 0L; window = 0L; DavinciWindowsGeometry.actual = 0L; return; }
        if (width > 0 && height > 0) requested = Integer.toUnsignedLong(width) | (long) height << 32;
    }

    static void fit(Pointer pointer)
    {
        long size = requested, handle = Pointer.nativeValue(pointer);
        if (size == 0) return;
        /* Fixed project-manager dialogs and cinema windows retain their own geometry. */
        if ((User32.INSTANCE.GetWindowLong(DavinciWindowsInput.hwnd(pointer), -16) & 0x00040000) == 0) return;
        RECT outer = new RECT(), client = new RECT();
        if (!User32.INSTANCE.GetWindowRect(DavinciWindowsInput.hwnd(pointer), outer)
            || !User32.INSTANCE.GetClientRect(DavinciWindowsInput.hwnd(pointer), client))
            throw new IllegalStateException("Resolve window size unavailable");
        long actual = Integer.toUnsignedLong(client.right) | (long) client.bottom << 32;
        if (size == applied && handle == window && handle == DavinciWindowsGeometry.window
            && actual == DavinciWindowsGeometry.actual) return;
        int width = (int) size, height = (int) (size >>> 32);
        if (client.right != width || client.bottom != height)
        {
            /* The measured non-client border handles Qt custom chrome as well as Windows DPI. */
            if (!User32.INSTANCE.SetWindowPos(DavinciWindowsInput.hwnd(pointer), null, 0, 0,
                width + outer.right - outer.left - client.right,
                height + outer.bottom - outer.top - client.bottom, 0x0010 | 0x0002 | 0x0004 | 0x4000))
                throw new IllegalStateException("Could not resize Resolve: " + com.sun.jna.Native.getLastError());
        }
        applied = size;
        window = handle;
        if (!User32.INSTANCE.GetClientRect(DavinciWindowsInput.hwnd(pointer), client))
            throw new IllegalStateException("Resolve size after fitting is unavailable");
        DavinciWindowsGeometry.window = handle;
        DavinciWindowsGeometry.actual = Integer.toUnsignedLong(client.right) | (long) client.bottom << 32;
    }
}
