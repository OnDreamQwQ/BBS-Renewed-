package com.davincilink;

import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.ptr.IntByReference;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** A windowless sender shares only Resolve's queue, never Minecraft's window thread. */
final class DavinciWindowsKeyboard
{
    private static final byte[] held = new byte[256];
    private static final AtomicInteger pending = new AtomicInteger();
    private static final ThreadPoolExecutor sender = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(256), task ->
        {
            Thread thread = new Thread(task, "davincilink-keyboard");
            thread.setDaemon(true);
            return thread;
        });
    private static volatile int modifiers;
    private static volatile long lastProgress = System.nanoTime();
    private static volatile String failure = "";
    /* Sender-thread state; kept through a chord and restored after its final release. */
    private static int attachedThread;
    private static long attachedProcess;
    private static byte[] saved;

    private DavinciWindowsKeyboard() {}

    static int modifiers() { return modifiers; }

    static synchronized void releaseAll(boolean wait)
    {
        java.util.Arrays.fill(held, (byte) 0);
        modifiers = 0;
        java.util.List<Runnable> discarded = new java.util.ArrayList<>();
        sender.getQueue().drainTo(discarded);
        for (Runnable task : discarded)
        {
            if (task instanceof Event) pending.decrementAndGet();
            else if (task instanceof Future<?> future) future.cancel(false);
        }
        Future<?> released = sender.submit(DavinciWindowsKeyboard::detach);
        if (wait)
        {
            try { released.get(500, TimeUnit.MILLISECONDS); }
            catch (Exception error)
            {
                failure = "Resolve keyboard cleanup: " + error;
                com.mojang.logging.LogUtils.getLogger().error("[davincilink] {}", failure);
            }
        }
    }

    static String error()
    {
        if (!failure.isEmpty()) return failure;
        return pending.get() > 0 && System.nanoTime() - lastProgress > 1_000_000_000L
            ? "Resolve keyboard input is not responding." : "";
    }

    static synchronized void key(Pointer window, int key, boolean down)
    {
        if (key <= 0 || key > 255) throw new IllegalArgumentException("Invalid Resolve key " + key);
        boolean repeated = held[key] != 0;
        held[key] = down ? (byte) 128 : 0;
        held[0x10] = (byte) (held[0xa0] | held[0xa1]);
        held[0x11] = (byte) (held[0xa2] | held[0xa3]);
        held[0x12] = (byte) (held[0xa4] | held[0xa5]);
        modifiers = (held[0x10] == 0 ? 0 : 4) | (held[0x11] == 0 ? 0 : 8);
        IntByReference pid = new IntByReference();
        User32.INSTANCE.GetWindowThreadProcessId(DavinciWindowsInput.hwnd(window), pid);
        if (pending.getAndIncrement() == 0) lastProgress = System.nanoTime();
        try { sender.execute(new Event(window, pid.getValue(), key, down, repeated, held.clone())); }
        catch (RejectedExecutionException error)
        {
            pending.decrementAndGet();
            failure = "Resolve keyboard queue is full.";
            throw new IllegalStateException(failure, error);
        }
    }

    private static void detach()
    {
        if (attachedThread == 0) return;
        int previous = attachedThread;
        attachedThread = 0;
        boolean restored = saved == null || DavinciWindowsInput.Api.LIB.SetKeyboardState(saved);
        saved = null;
        boolean detached = User32.INSTANCE.AttachThreadInput(new DWORD(Kernel32.INSTANCE.GetCurrentThreadId()), new DWORD(previous), false);
        if ((!restored || !detached) && ProcessHandle.of(attachedProcess).map(ProcessHandle::isAlive).orElse(false))
        {
            failure = "Cannot restore Resolve keyboard state";
            com.mojang.logging.LogUtils.getLogger().error("[davincilink] {}", failure);
            throw new IllegalStateException(failure);
        }
    }

    private record Event(Pointer window, int pid, int key, boolean down, boolean repeated, byte[] state) implements Runnable
    {
        @Override public void run()
        {
            try
            {
                IntByReference current = new IntByReference();
                HWND target = DavinciWindowsInput.hwnd(this.window);
                int thread = User32.INSTANCE.GetWindowThreadProcessId(target, current);
                if (thread == 0 || current.getValue() != this.pid)
                {
                    detach();
                    if (this.down) throw new IllegalStateException("Resolve keyboard window is gone");
                    return;
                }
                if (attachedThread != thread)
                {
                    detach();
                    if (!User32.INSTANCE.AttachThreadInput(new DWORD(Kernel32.INSTANCE.GetCurrentThreadId()), new DWORD(thread), true))
                        throw new IllegalStateException("Cannot attach Resolve keyboard sender");
                    attachedThread = thread;
                    attachedProcess = Integer.toUnsignedLong(this.pid);
                    saved = new byte[256];
                    if (!User32.INSTANCE.GetKeyboardState(saved))
                    {
                        saved = null;
                        throw new IllegalStateException("Cannot read Resolve keyboard state");
                    }
                }
                byte[] keyboard = saved.clone();
                boolean released = true;
                for (int index = 0; index < keyboard.length; index++)
                {
                    keyboard[index] = (byte) ((saved[index] & 1) | (this.state[index] & 128));
                    if (this.state[index] != 0) released = false;
                }
                if (!DavinciWindowsInput.Api.LIB.SetKeyboardState(keyboard)) throw new IllegalStateException("Cannot set Resolve keyboard state");
                int messageKey = switch (this.key)
                {
                    case 0xa0, 0xa1 -> 0x10;
                    case 0xa2, 0xa3 -> 0x11;
                    case 0xa4, 0xa5 -> 0x12;
                    default -> this.key;
                };
                int scan = User32.INSTANCE.MapVirtualKeyEx(this.key, 4, User32.INSTANCE.GetKeyboardLayout(thread));
                boolean alt = this.state[0x12] != 0 || this.key == 0xa4 || this.key == 0xa5;
                long parameter = 1L | ((long) (scan & 255) << 16) | (scan > 255 ? 1L << 24 : 0L)
                    | (alt ? 1L << 29 : 0L) | (this.down ? (this.repeated ? 1L << 30 : 0L) : 3L << 30);
                int message = alt ? (this.down ? 0x104 : 0x105) : (this.down ? 0x100 : 0x101);
                if (!DavinciWindowsInput.Api.LIB.PostMessage(target, message, new WPARAM(messageKey), new LPARAM(parameter)))
                    throw new IllegalStateException("Resolve keyboard message failed: " + com.sun.jna.Native.getLastError());
                Thread.sleep(10);
                if (released) detach();
                failure = "";
            }
            catch (Exception error)
            {
                failure = error.toString();
                try { detach(); }
                catch (RuntimeException cleanup) { failure += "; " + cleanup; }
                com.mojang.logging.LogUtils.getLogger().error("[davincilink] {}", failure);
            }
            finally { lastProgress = System.nanoTime(); pending.decrementAndGet(); }
        }
    }
}
