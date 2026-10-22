package com.davincilink;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.ptr.IntByReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Accessibility triggers QAction without QMenu's ordinary mouse-release dismissal. */
final class DavinciMenuDismiss
{
    private DavinciMenuDismiss() {}

    static List<Map.Entry<HWND, Integer>> before(HWND menu)
    {
        IntByReference expected = new IntByReference();
        User32.INSTANCE.GetWindowThreadProcessId(menu, expected);
        List<Map.Entry<HWND, Integer>> menus = new ArrayList<>();
        User32.INSTANCE.EnumWindows((window, ignored) ->
        {
            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(window, pid);
            if (pid.getValue() != expected.getValue() || !User32.INSTANCE.IsWindowVisible(window)) return true;
            char[] name = new char[256];
            User32.INSTANCE.GetClassName(window, name, name.length);
            if (Native.toString(name).contains("QWindowPopup")) menus.add(Map.entry(window, pid.getValue()));
            return true;
        }, null);
        return menus;
    }

    static void after(List<Map.Entry<HWND, Integer>> menus)
    {
        for (Map.Entry<HWND, Integer> entry : menus)
        {
            HWND menu = entry.getKey();
            IntByReference pid = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(menu, pid);
            if (pid.getValue() == entry.getValue() && User32.INSTANCE.IsWindowVisible(menu))
                if (!DavinciWindowsInput.Api.LIB.PostMessage(menu, 0x0010, new WPARAM(0), new LPARAM(0)) && User32.INSTANCE.IsWindow(menu))
                    throw new IllegalStateException("Resolve menu dismissal failed: " + Native.getLastError());
        }
    }
}
