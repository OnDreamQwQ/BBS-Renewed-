package com.davincilink;

import com.sun.jna.*;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.*;
import com.sun.jna.ptr.PointerByReference;
import com.sun.jna.win32.StdCallLibrary;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.WritableByteChannel;

/** D3D11 staging readback, native BGRA rows; no colour conversion and no per-frame heap arrays. */
final class DavinciWgcPixels implements AutoCloseable
{
    interface Api extends StdCallLibrary
    {
        Api D3D = Native.load("d3d11", Api.class), DWM = Native.load("dwmapi", Api.class);
        int D3D11CreateDevice(Pointer adapter, int driver, Pointer software, int flags, Pointer levels, int count,
            int sdk, PointerByReference device, Pointer feature, PointerByReference context);
        int CreateDirect3D11DeviceFromDXGIDevice(Pointer device, PointerByReference result);
        int DwmGetWindowAttribute(HWND window, int attribute, RECT value, int size);
    }
    interface Coordinates extends StdCallLibrary
    {
        Coordinates LIB = Native.load("user32", Coordinates.class);
        boolean ClientToScreen(HWND window, POINT point);
        boolean SetProcessDpiAwarenessContext(Pointer context);
    }

    final DavinciWinrt device, context, winrt, staging;
    private final int width, height;
    private final ByteBuffer pixels;
    private final Memory box = new Memory(24), mapped = new Memory(Native.POINTER_SIZE + 8L);

    DavinciWgcPixels(int width, int height) throws IOException
    {
        this(width, height, null);
    }

    DavinciWgcPixels(int width, int height, DavinciWgcPixels shared) throws IOException
    {
        this.width = width;
        this.height = height;
        this.pixels = ByteBuffer.allocateDirect(Math.multiplyExact(Math.multiplyExact(width, height), 4));
        if (shared == null)
        {
            PointerByReference device = new PointerByReference(), context = new PointerByReference(), runtime = new PointerByReference();
            DavinciWinrt.check(Api.D3D.D3D11CreateDevice(null, 1, null, 32, null, 0, 7, device, null, context), "D3D11CreateDevice");
            this.device = new DavinciWinrt(device.getValue());
            this.context = new DavinciWinrt(context.getValue());
            try (DavinciWinrt dxgi = this.device.query("54ec77fa-1377-44e6-8c32-88fd5f44c84c"))
            {
                DavinciWinrt.check(Api.D3D.CreateDirect3D11DeviceFromDXGIDevice(dxgi.pointer, runtime), "CreateDirect3D11DeviceFromDXGIDevice");
            }
            this.winrt = new DavinciWinrt(runtime.getValue());
        }
        else
        {
            shared.device.plain(1); shared.context.plain(1); shared.winrt.plain(1);
            this.device = new DavinciWinrt(shared.device.pointer);
            this.context = new DavinciWinrt(shared.context.pointer);
            this.winrt = new DavinciWinrt(shared.winrt.pointer);
        }
        try (Memory description = new Memory(44))
        {
            description.clear();
            int[] values = {width, height, 1, 1, 87, 1, 0, 3, 0, 0x20000, 0};
            description.write(0, values, 0, values.length);
            this.staging = this.device.object(5, description, null);
        }
    }

    void write(DavinciWinrt frame, HWND window, WritableByteChannel output) throws IOException
    {
        RECT client = new RECT(), bounds = new RECT();
        POINT origin = new POINT();
        if (!User32.INSTANCE.GetClientRect(window, client) || !Coordinates.LIB.ClientToScreen(window, origin))
            throw new IOException("Resolve capture window is gone");
        DavinciWinrt.check(Api.DWM.DwmGetWindowAttribute(window, 9, bounds, bounds.size()), "DwmGetWindowAttribute");
        if (client.right != this.width || client.bottom != this.height) throw new IOException("Resolve capture window resized");
        int left = Math.max(0, origin.x - bounds.left), top = Math.max(0, origin.y - bounds.top);
        int[] region = {left, top, 0, left + this.width, top + this.height, 1};
        this.box.write(0, region, 0, region.length);
        try (DavinciWinrt surface = frame.object(6);
             DavinciWinrt access = surface.query("a9b3d012-3df2-4ee3-b8d1-8695f457d3c1");
             DavinciWinrt texture = access.object(3, new Guid.GUID("6f15aaf2-d208-4e89-9ab4-489535d34f9c")))
        {
            this.context.plain(46, this.staging.pointer, 0, 0, 0, 0, texture.pointer, 0, this.box);
        }
        this.context.call(14, this.staging.pointer, 0, 1, 0, this.mapped);
        try
        {
            int pitch = this.mapped.getInt(Native.POINTER_SIZE);
            ByteBuffer source = this.mapped.getPointer(0).getByteBuffer(0, (long) pitch * this.height);
            this.pixels.clear();
            for (int y = 0; y < this.height; y++)
            {
                source.limit(y * pitch + this.width * 4).position(y * pitch);
                this.pixels.put(source);
            }
            this.pixels.flip();
        }
        finally { this.context.plain(15, this.staging.pointer, 0); }
        while (this.pixels.hasRemaining()) output.write(this.pixels);
    }

    @Override public void close()
    {
        this.staging.close(); this.winrt.close(); this.context.close(); this.device.close();
        this.box.close(); this.mapped.close();
    }
}
