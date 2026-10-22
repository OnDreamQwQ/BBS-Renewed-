package com.davincilink;

import java.io.IOException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicBoolean;

/** Parent window changes invalidate WGC's cached secondary-window composition. */
final class DavinciWgcControl
{
    private final AtomicBoolean changed = new AtomicBoolean();

    DavinciWgcControl(Semaphore ready)
    {
        Thread input = new Thread(() ->
        {
            try
            {
                while (System.in.read() != -1) { this.changed.set(true); ready.release(); }
            }
            catch (IOException error) { System.err.println("WGC control pipe: " + error); }
        }, "wgc-window-changes");
        input.setDaemon(true);
        input.start();
    }

    boolean refresh() { return this.changed.getAndSet(false); }

    static DavinciWinrt start(DavinciWinrt pool, DavinciWinrt item) throws IOException
    {
        DavinciWinrt session = pool.object(10, item.pointer);
        try
        {
            try (DavinciWinrt secondary = session.query("d7419236-be20-5e9f-bcd6-c4e98fd6afdc")) { secondary.call(7, (byte) 1); }
            catch (IOException unsupported) { throw new IOException("Resolve tab menus require Windows 11 24H2 or newer", unsupported); }
            try (DavinciWinrt cursor = session.query("2c39ae40-7d2e-5044-804e-8b6799d4cf9e")) { cursor.call(7, (byte) 0); }
            try (DavinciWinrt border = session.query("f2cdd966-22ae-5ea1-9596-3a289344c3be")) { border.call(7, (byte) 0); }
            try (DavinciWinrt interval = session.query("67c0ea62-1f85-5061-925a-239be0ac09cb")) { interval.call(7, 10_000_000L / 60); }
            session.call(6);
            return session;
        }
        catch (IOException error) { session.close(); throw error; }
    }
}
