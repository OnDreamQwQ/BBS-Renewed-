package com.davincilink;

import com.sun.jna.*;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary.StdCallCallback;

import java.util.concurrent.Semaphore;

/** Pinned IUnknown delegate; the WGC callback only wakes the capture thread. */
final class DavinciWinrtEvent
{
    public interface Query extends StdCallCallback { int invoke(Pointer self, Pointer iid, PointerByReference result); }
    public interface Ref extends StdCallCallback { int invoke(Pointer self); }
    public interface Invoke extends StdCallCallback { int invoke(Pointer self, Pointer sender, Pointer args); }

    final Semaphore ready = new Semaphore(0);
    final Memory pointer = new Memory(Native.POINTER_SIZE);
    private final Memory table = new Memory(4L * Native.POINTER_SIZE);
    private final Query query = (self, iid, result) ->
    {
        String id = new Guid.GUID(iid).toGuidString().toLowerCase(java.util.Locale.ROOT);
        if (id.equals("{00000000-0000-0000-c000-000000000046}")
            || id.equals("{94ea2b94-e9cc-49e0-c0ff-ee64ca8f5b90}")
            || id.equals("{51a947f7-79cf-5a3e-a3a5-1289cfa6dfe8}"))
        {
            result.setValue(this.pointer);
            return 0;
        }
        result.setValue(null);
        return 0x80004002;
    };
    private final Ref reference = self -> 1;
    private final Invoke invoke = (self, sender, args) -> { this.ready.release(); return 0; };

    DavinciWinrtEvent()
    {
        this.table.setPointer(0, CallbackReference.getFunctionPointer(this.query));
        this.table.setPointer(Native.POINTER_SIZE, CallbackReference.getFunctionPointer(this.reference));
        this.table.setPointer(2L * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(this.reference));
        this.table.setPointer(3L * Native.POINTER_SIZE, CallbackReference.getFunctionPointer(this.invoke));
        this.pointer.setPointer(0, this.table);
    }
}
