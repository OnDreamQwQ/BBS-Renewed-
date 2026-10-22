package com.davincilink;

import com.sun.jna.*;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.io.IOException;

/** Small WinRT ABI binding; interface slots follow the Windows SDK, not Java object layouts. */
final class DavinciWinrt implements AutoCloseable
{
    interface Runtime extends StdCallLibrary
    {
        Runtime LIB = Native.load("combase", Runtime.class);
        int RoInitialize(int mode);
        void RoUninitialize();
        int WindowsCreateString(WString text, int length, PointerByReference string);
        int WindowsDeleteString(Pointer string);
        int RoGetActivationFactory(Pointer name, Guid.GUID iid, PointerByReference factory);
    }

    final Pointer pointer;

    DavinciWinrt(Pointer pointer)
    {
        if (pointer == null) throw new IllegalArgumentException("Null COM object");
        this.pointer = pointer;
    }

    static void check(int result, String operation) throws IOException
    {
        if (result < 0) throw new IOException(operation + " failed: HRESULT 0x" + Integer.toHexString(result));
    }

    private Object[] arguments(Object[] values)
    {
        Object[] arguments = new Object[values.length + 1];
        arguments[0] = this.pointer;
        System.arraycopy(values, 0, arguments, 1, values.length);
        return arguments;
    }

    private Function function(int slot)
    {
        return Function.getFunction(this.pointer.getPointer(0).getPointer((long) slot * Native.POINTER_SIZE), Function.ALT_CONVENTION);
    }

    void call(int slot, Object... values) throws IOException
    {
        check(this.function(slot).invokeInt(this.arguments(values)), "WinRT slot " + slot);
    }

    void plain(int slot, Object... values) { this.function(slot).invokeVoid(this.arguments(values)); }

    DavinciWinrt object(int slot, Object... values) throws IOException
    {
        PointerByReference result = new PointerByReference();
        Object[] arguments = java.util.Arrays.copyOf(values, values.length + 1);
        arguments[values.length] = result;
        this.call(slot, arguments);
        return result.getValue() == null ? null : new DavinciWinrt(result.getValue());
    }

    DavinciWinrt query(String iid) throws IOException { return this.object(0, new Guid.GUID(iid)); }

    void dispose() throws IOException
    {
        try (DavinciWinrt closable = this.query("30d5a829-7fa4-4026-83bb-d75bae4ea99e")) { closable.call(6); }
    }

    static DavinciWinrt factory(String name, String iid) throws IOException
    {
        PointerByReference string = new PointerByReference(), result = new PointerByReference();
        check(Runtime.LIB.WindowsCreateString(new WString(name), name.length(), string), "WindowsCreateString");
        try
        {
            check(Runtime.LIB.RoGetActivationFactory(string.getValue(), new Guid.GUID(iid), result), "RoGetActivationFactory " + name);
            DavinciWinrt factory = new DavinciWinrt(result.getValue());
            try
            {
                if (name.startsWith("Windows.Graphics.Capture.")) DavinciWgcLibrary.pin();
                return factory;
            }
            catch (IOException error) { factory.close(); throw error; }
        }
        finally { Runtime.LIB.WindowsDeleteString(string.getValue()); }
    }

    @Override public void close() { this.plain(2); }
}
