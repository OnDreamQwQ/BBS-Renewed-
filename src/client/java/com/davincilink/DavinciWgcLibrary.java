package com.davincilink;

import com.sun.jna.Function;
import com.sun.jna.Native;
import com.sun.jna.NativeLibrary;
import com.sun.jna.WString;
import com.sun.jna.ptr.PointerByReference;
import java.io.IOException;

/** WGC can finish internal callbacks after RoUninitialize; keep its code mapped until process exit. */
final class DavinciWgcLibrary
{
    private static boolean pinned;

    static synchronized void pin() throws IOException
    {
        if (pinned) return;
        PointerByReference module = new PointerByReference();
        int result = NativeLibrary.getInstance("kernel32").getFunction("GetModuleHandleExW", Function.ALT_CONVENTION)
            .invokeInt(new Object[] {1, new WString("GraphicsCapture.dll"), module});
        if (result == 0 || module.getValue() == null)
            throw new IOException("Cannot retain Windows capture runtime: " + Native.getLastError());
        pinned = true;
    }
}
