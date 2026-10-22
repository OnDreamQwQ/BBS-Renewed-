package com.davincilink;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.Ole32;
import com.sun.jna.platform.win32.OleAuto;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WTypes.BSTR;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.ptr.PointerByReference;
import java.io.IOException;
import java.util.concurrent.*;

/** Stop native playback before Free's pending Fusion calls are drained on shutdown. */
final class DavinciWindowsPlaybackStop
{
    private static final ExecutorService worker = Executors.newSingleThreadExecutor(task ->
    {
        Thread thread = new Thread(task, "davincilink-stop-playback");
        thread.setDaemon(true); return thread;
    });

    static void stop(String display, ProcessHandle process)
    {
        if (process == null || !process.isAlive()) return;
        if (display == null || !display.matches("hwnd:[0-9]+")
            || process.parent().map(ProcessHandle::pid).orElse(-1L) != ProcessHandle.current().pid())
            throw new IllegalStateException("Native stop requires this game's owned Resolve window");
        HWND window = new HWND(Pointer.createConstant(Long.parseUnsignedLong(display.substring(5))));
        Future<?> stopped = worker.submit(() ->
        {
            try { invoke(window, process.pid()); }
            catch (IOException error) { throw new IllegalStateException(error); }
        });
        try { stopped.get(2, TimeUnit.SECONDS); }
        catch (Exception error)
        {
            stopped.cancel(true);
            throw new IllegalStateException("Cannot stop Resolve playback before saving", error);
        }
    }

    private static String name(DavinciWinrt element) throws IOException
    {
        PointerByReference text = new PointerByReference(); element.call(23, text);
        if (text.getValue() == null) return "";
        try { return text.getValue().getWideString(0); }
        finally { OleAuto.INSTANCE.SysFreeString(new BSTR(text.getValue())); }
    }

    private static DavinciWinrt find(DavinciWinrt parent, DavinciWinrt condition, int scope,
        int type, String wanted) throws IOException
    {
        try (DavinciWinrt elements = parent.object(6, scope, condition.pointer))
        {
            IntByReference count = new IntByReference(), value = new IntByReference(); elements.call(3, count);
            if (count.getValue() > 512) throw new IOException("Unexpected Resolve menu tree size");
            for (int index = 0; index < count.getValue(); index++)
            {
                try (DavinciWinrt item = elements.object(4, index))
                {
                    item.call(21, value);
                    if (value.getValue() != type || wanted != null && !wanted.equals(name(item))) continue;
                    item.plain(1); return new DavinciWinrt(item.pointer);
                }
            }
        }
        return null;
    }

    private static void invoke(HWND window, long expected) throws IOException
    {
        IntByReference owner = new IntByReference(); User32.INSTANCE.GetWindowThreadProcessId(window, owner);
        if (Integer.toUnsignedLong(owner.getValue()) != expected) throw new IOException("Owned Resolve window changed");
        DavinciWinrt.check(Ole32.INSTANCE.CoInitializeEx(null, 0).intValue(), "Playback CoInitializeEx");
        try
        {
            PointerByReference pointer = new PointerByReference();
            DavinciWinrt.check(Ole32.INSTANCE.CoCreateInstance(new Guid.GUID("ff48dba4-60ef-4201-aa87-54103eef594e"),
                null, 1, new Guid.GUID("30cbe57d-d9d0-452a-ab13-7ac5ac4825ee"), pointer).intValue(), "Playback UIAutomation");
            try (DavinciWinrt automation = new DavinciWinrt(pointer.getValue());
                 DavinciWinrt root = automation.object(6, window);
                 DavinciWinrt condition = automation.object(21);
                 DavinciWinrt bar = find(root, condition, 2, 50010, null))
            {
                if (bar == null) throw new IOException("Resolve main menu is not available");
                try (DavinciWinrt playback = find(bar, condition, 2, 50011, "Playback"))
                {
                    if (playback == null) throw new IOException("Resolve Playback menu was not found");
                    RECT bounds = new RECT(); playback.call(43, bounds);
                    POINT origin = new POINT();
                    if (!DavinciWgcPixels.Coordinates.LIB.ClientToScreen(window, origin)) throw new IOException("Resolve menu origin lost");
                    Pointer target = window.getPointer();
                    DavinciWindowsInput.move(target, (bounds.left + bounds.right) / 2 - origin.x,
                        (bounds.top + bounds.bottom) / 2 - origin.y);
                    /* Expanding with UIA activates Qt. The normal virtual mouse path preserves the foreground. */
                    DavinciWindowsInput.button(target, 1, true); DavinciWindowsInput.button(target, 1, false);
                    try
                    {
                        long deadline = System.nanoTime() + 600_000_000L;
                        do
                        {
                            try (DavinciWinrt action = find(playback, condition, 4, 50011, "Stop"))
                            {
                                if (action != null)
                                {
                                    try (DavinciWinrt pattern = action.object(16, 10000)) { pattern.call(3); }
                                    return;
                                }
                            }
                            try { Thread.sleep(20); }
                            catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IOException(error); }
                        } while (System.nanoTime() < deadline);
                        throw new IOException("Resolve Stop action did not become available");
                    }
                    finally { DavinciMenuDismiss.after(DavinciMenuDismiss.before(window)); }
                }
            }
        }
        finally { Ole32.INSTANCE.CoUninitialize(); }
    }
}
