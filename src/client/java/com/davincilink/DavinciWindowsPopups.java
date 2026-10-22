package com.davincilink;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.ptr.IntByReference;

import java.util.ArrayList;
import java.util.List;

/** Qt menus are unowned top-level windows. WGC includes them only beside the main window in Z order. */
final class DavinciWindowsPopups
{
    private interface Api extends com.sun.jna.win32.StdCallLibrary
    {
        Api LIB = com.sun.jna.Native.load("user32", Api.class, com.sun.jna.win32.W32APIOptions.DEFAULT_OPTIONS);
        boolean ClientToScreen(HWND window, POINT point);
        boolean ScreenToClient(HWND window, POINT point);
    }
    private DavinciWindowsPopups() {}

    private static int pid(HWND window)
    {
        IntByReference pid = new IntByReference();
        User32.INSTANCE.GetWindowThreadProcessId(window, pid);
        return pid.getValue();
    }

    private static List<HWND> windows(Pointer root)
    {
        List<HWND> windows = new ArrayList<>();
        HWND main = DavinciWindowsInput.hwnd(root);
        int owner = pid(main);
        RECT bounds = new RECT();
        if (owner == 0 || !User32.INSTANCE.GetWindowRect(main, bounds)) return windows;
        User32.INSTANCE.EnumWindows((window, ignored) ->
        {
            if (window.equals(main) || !User32.INSTANCE.IsWindowVisible(window) || pid(window) != owner) return true;
            int style = User32.INSTANCE.GetWindowLong(window, -16), extended = User32.INSTANCE.GetWindowLong(window, -20);
            if ((style & 0x80000000) == 0 && (extended & 0x80) == 0) return true;
            RECT rectangle = new RECT();
            if (User32.INSTANCE.GetWindowRect(window, rectangle) && rectangle.right > bounds.left
                && rectangle.left < bounds.right && rectangle.bottom > bounds.top && rectangle.top < bounds.bottom)
                windows.add(window);
            return true;
        }, null);
        return windows;
    }

    static void group(Pointer root)
    {
        HWND[] game = {null};
        long[] largest = {0};
        User32.INSTANCE.EnumWindows((window, ignored) ->
        {
            if (!User32.INSTANCE.IsWindowVisible(window) || Integer.toUnsignedLong(pid(window)) != ProcessHandle.current().pid()) return true;
            RECT bounds = new RECT();
            if (User32.INSTANCE.GetWindowRect(window, bounds))
            {
                long area = (long) (bounds.right - bounds.left) * (bounds.bottom - bounds.top);
                if (area > largest[0]) { largest[0] = area; game[0] = window; }
            }
            return true;
        }, null);
        if (game[0] == null) return;
        List<HWND> stack = windows(root);
        DavinciWindowsPopupHit.update(root, stack);
        stack.add(DavinciWindowsInput.hwnd(root));
        HWND previous = game[0];
        boolean adjacent = true;
        for (HWND window : stack)
        {
            HWND next = User32.INSTANCE.GetWindow(previous, new DWORD(2));
            while (next != null && !User32.INSTANCE.IsWindowVisible(next)) next = User32.INSTANCE.GetWindow(next, new DWORD(2));
            if (!window.equals(next)) adjacent = false;
            previous = window;
        }
        if (!adjacent)
            for (int index = stack.size() - 1; index >= 0; index--)
                if (!User32.INSTANCE.SetWindowPos(stack.get(index), game[0], 0, 0, 0, 0, 0x0010 | 0x0001 | 0x0002))
                    throw new IllegalStateException("Could not keep Resolve menus behind Minecraft: " + com.sun.jna.Native.getLastError());
        DavinciWindowsPopupFrames.changed(root, stack);
    }

    static HWND pointer(Pointer root, int x, int y)
    {
        POINT point = new POINT(x, y);
        if (!Api.LIB.ClientToScreen(DavinciWindowsInput.hwnd(root), point)) throw new IllegalStateException("Resolve pointer origin lost");
        for (HWND window : windows(root))
        {
            if ((User32.INSTANCE.GetWindowLong(window, -20) & (0x20 | 0x08000000)) != 0) continue;
            RECT bounds = new RECT();
            if (User32.INSTANCE.GetWindowRect(window, bounds) && point.x >= bounds.left && point.x < bounds.right
                && point.y >= bounds.top && point.y < bounds.bottom) return window;
        }
        return DavinciWindowsInput.hwnd(root);
    }

    static POINT point(Pointer root, HWND target, int x, int y)
    {
        POINT point = new POINT(x, y);
        if (!Api.LIB.ClientToScreen(DavinciWindowsInput.hwnd(root), point)
            || !Api.LIB.ScreenToClient(target, point)) throw new IllegalStateException("Resolve popup coordinates lost");
        return point;
    }

    static Pointer keyboard(Pointer root)
    {
        for (HWND window : windows(root))
            if ((User32.INSTANCE.GetWindowLong(window, -20) & (0x20 | 0x08000000)) == 0) return window.getPointer();
        return root;
    }
}
