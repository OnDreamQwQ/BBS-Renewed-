package com.davincilink;

import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.platform.win32.WinUser.LASTINPUTINFO;
import com.sun.jna.ptr.IntByReference;

/** Restore the game's foreground on its window thread, only if no real input superseded it. */
final class DavinciWindowsFocusRestore
{
    private static final java.util.concurrent.atomic.AtomicBoolean pending = new java.util.concurrent.atomic.AtomicBoolean();
    private static volatile String failure = "";

    private DavinciWindowsFocusRestore() {}

    static String request(HWND previous, int input, long resolve)
    {
        if (pending.compareAndSet(false, true))
            net.minecraft.client.Minecraft.getInstance().execute(new Restore(previous, input, resolve));
        return failure;
    }

    private record Restore(HWND previous, int input, long resolve) implements Runnable
    {
        @Override public void run()
        {
            try
            {
                HWND foreground = User32.INSTANCE.GetForegroundWindow();
                IntByReference pid = new IntByReference();
                User32.INSTANCE.GetWindowThreadProcessId(foreground, pid);
                LASTINPUTINFO latest = new LASTINPUTINFO();
                latest.cbSize = latest.size();
                if (!User32.INSTANCE.GetLastInputInfo(latest)) throw new IllegalStateException("Cannot read foreground input time");
                if (Integer.toUnsignedLong(pid.getValue()) != this.resolve || latest.dwTime != this.input
                    || !User32.INSTANCE.IsWindow(this.previous)) { failure = ""; return; }
                /* SDL can iconify a fullscreen game when a Qt dialog activates. */
                if (DavinciWindowsInput.minimized(this.previous.getPointer())) User32.INSTANCE.ShowWindow(this.previous, 9);
                /* Joining Resolve's input queue makes this synchronous and can freeze Minecraft
                 * when Resolve is not pumping messages. Keep the foreground queues independent. */
                if (!User32.INSTANCE.SetForegroundWindow(this.previous))
                    throw new IllegalStateException("Resolve activated itself; could not restore the previous window");
                failure = "";
            }
            catch (RuntimeException error)
            {
                if (!failure.equals(error.toString())) com.mojang.logging.LogUtils.getLogger().error("[davincilink] {}", error.toString());
                failure = error.toString();
            }
            finally { pending.set(false); }
        }
    }
}
