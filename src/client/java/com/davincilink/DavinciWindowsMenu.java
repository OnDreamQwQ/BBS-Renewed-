package com.davincilink;

import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;

import java.io.IOException;
import java.util.concurrent.Executors;

/** Qt menus consult the physical cursor on release; accessibility invokes the exact virtual target. */
final class DavinciWindowsMenu
{
    static volatile String failure = "";
    private static final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor(task ->
    {
        Thread thread = new Thread(task, "davincilink-menu-accessibility");
        thread.setDaemon(true);
        return thread;
    });

    private DavinciWindowsMenu() {}

    static void click(HWND window, POINT point)
    {
        IntByReference pid = new IntByReference();
        User32.INSTANCE.GetWindowThreadProcessId(window, pid);
        int expected = pid.getValue(), x = point.x, y = point.y;
        failure = "";
        worker.execute(() ->
        {
            IntByReference current = new IntByReference();
            User32.INSTANCE.GetWindowThreadProcessId(window, current);
            if (current.getValue() != expected || !User32.INSTANCE.IsWindowVisible(window)) return;
            try
            {
                DavinciWinrt.check(Ole32.INSTANCE.CoInitializeEx(null, 0).intValue(), "Menu CoInitializeEx");
                try { invoke(window, x, y); }
                finally { Ole32.INSTANCE.CoUninitialize(); }
                failure = "";
            }
            catch (Exception error)
            {
                failure = "Resolve menu: " + error;
                com.mojang.logging.LogUtils.getLogger().error("[davincilink] {}", failure);
            }
        });
    }

    private static void invoke(HWND window, int x, int y) throws IOException
    {
        PointerByReference pointer = new PointerByReference();
        DavinciWinrt.check(Ole32.INSTANCE.CoCreateInstance(new Guid.GUID("ff48dba4-60ef-4201-aa87-54103eef594e"),
            null, 1, new Guid.GUID("30cbe57d-d9d0-452a-ab13-7ac5ac4825ee"), pointer).intValue(), "Create UIAutomation");
        DavinciWinrt selected = null;
        long smallest = Long.MAX_VALUE;
        try (DavinciWinrt automation = new DavinciWinrt(pointer.getValue());
             DavinciWinrt root = automation.object(6, window);
             DavinciWinrt condition = automation.object(21);
             DavinciWinrt elements = root.object(6, 4, condition.pointer))
        {
            IntByReference length = new IntByReference(), value = new IntByReference();
            elements.call(3, length);
            for (int index = 0; index < length.getValue(); index++)
            {
                try (DavinciWinrt item = elements.object(4, index))
                {
                    item.call(21, value);
                    if (value.getValue() != 50011 && value.getValue() != 50000) continue;
                    item.call(28, value);
                    if (value.getValue() == 0) continue;
                    item.call(38, value);
                    if (value.getValue() != 0) continue;
                    RECT bounds = new RECT();
                    item.call(43, bounds);
                    long area = (long) (bounds.right - bounds.left) * (bounds.bottom - bounds.top);
                    if (x < bounds.left || x >= bounds.right || y < bounds.top || y >= bounds.bottom || area >= smallest) continue;
                    if (selected != null) selected.close();
                    item.plain(1);
                    selected = new DavinciWinrt(item.pointer);
                    smallest = area;
                }
            }
            if (selected == null) throw new IOException("No enabled menu item at " + x + "," + y);
            try
            {
                DavinciWinrt expand;
                try { expand = selected.object(16, 10005); }
                catch (IOException unsupported) { expand = null; }
                if (expand != null)
                {
                    try (DavinciWinrt pattern = expand)
                    {
                        pattern.call(5, value);
                        if (value.getValue() != 1) pattern.call(3);
                    }
                }
                else
                {
                    selected.call(21, value);
                    java.util.List<java.util.Map.Entry<HWND, Integer>> menus = value.getValue() == 50011 ? DavinciMenuDismiss.before(window) : java.util.List.of();
                    try (DavinciWinrt pattern = selected.object(16, 10000))
                    {
                        if (pattern == null) throw new IOException("Menu item has no InvokePattern");
                        pattern.call(3);
                    }
                    DavinciMenuDismiss.after(menus);
                }
            }
            finally { selected.close(); selected = null; }
        }
        finally { if (selected != null) selected.close(); }
    }
}
