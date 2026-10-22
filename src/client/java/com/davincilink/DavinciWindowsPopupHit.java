package com.davincilink;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.*;
import mchorse.bbs_mod.ui.utils.Area;

import java.util.ArrayList;
import java.util.List;

/** The same secondary windows included in WGC must receive input over the keyed viewer. */
final class DavinciWindowsPopupHit
{
    private record Box(int left, int top, int right, int bottom) {}
    private static volatile List<Box> boxes = List.of();

    private DavinciWindowsPopupHit() {}

    static void update(Pointer root, List<HWND> windows)
    {
        if (windows.isEmpty()) { boxes = List.of(); return; }
        POINT origin = new POINT();
        if (!DavinciWindowsInput.Api.LIB.ClientToScreen(DavinciWindowsInput.hwnd(root), origin))
            throw new IllegalStateException("Resolve popup hit-test origin lost");
        List<Box> next = new ArrayList<>();
        for (HWND window : windows)
        {
            if ((User32.INSTANCE.GetWindowLong(window, -20) & (0x20 | 0x08000000)) != 0) continue;
            RECT bounds = new RECT();
            if (User32.INSTANCE.GetWindowRect(window, bounds))
                next.add(new Box(bounds.left - origin.x, bounds.top - origin.y,
                    bounds.right - origin.x, bounds.bottom - origin.y));
        }
        boxes = List.copyOf(next);
    }

    static boolean covers(Area frame, int width, int height, int mouseX, int mouseY)
    {
        if (frame.w <= 0 || frame.h <= 0) return false;
        int x = (mouseX - frame.x) * width / frame.w;
        int y = (mouseY - frame.y) * height / frame.h;
        for (Box box : boxes)
            if (x >= box.left && x < box.right && y >= box.top && y < box.bottom) return true;
        return false;
    }
}
