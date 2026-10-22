package com.davincilink;

import com.sun.jna.Memory;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.Guid;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef.HWND;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/** One D3D device and Java runtime follow Resolve's changing top-level windows. */
public final class DavinciWgcStreamMain
{
    private record Request(long generation, long window, int width, int height) {}
    private DavinciWgcStreamMain() {}

    public static void main(String[] args) throws Exception
    {
        if (args.length != 1) throw new IllegalArgumentException("Expected parent PID");
        ProcessHandle parent = ProcessHandle.of(Long.parseLong(args[0])).orElseThrow();
        DavinciWgcPixels.Coordinates.LIB.SetProcessDpiAwarenessContext(Pointer.createConstant(-4));
        DavinciWinrt.check(DavinciWinrt.Runtime.LIB.RoInitialize(1), "Stream RoInitialize");
        DavinciWinrtEvent event = new DavinciWinrtEvent();
        AtomicReference<Request> requested = new AtomicReference<>();
        AtomicBoolean refresh = new AtomicBoolean();
        Thread control = new Thread(() ->
        {
            try
            {
                DataInputStream input = new DataInputStream(System.in);
                int command;
                while ((command = input.read()) != -1)
                {
                    if (command == 0) requested.set(null);
                    else if (command == 1) refresh.set(true);
                    else if (command == 2)
                    {
                        Request next = new Request(input.readLong(), input.readLong(), input.readInt(), input.readInt());
                        if (next.width <= 0 || next.height <= 0 || next.width > 16384 || next.height > 16384)
                            throw new IOException("Invalid WGC request dimensions");
                        requested.set(next);
                    }
                    else throw new IOException("Invalid WGC control byte: " + command);
                    event.ready.release();
                }
                System.exit(0);
            }
            catch (IOException error) { System.err.println(error); System.exit(1); }
        }, "wgc-stream-control");
        control.setDaemon(true);
        control.start();
        try (DavinciWgcPixels device = new DavinciWgcPixels(1, 1);
             FileOutputStream output = new FileOutputStream(FileDescriptor.out))
        {
            while (parent.isAlive())
            {
                Request request = requested.get();
                if (request == null || !User32.INSTANCE.IsWindow(new HWND(Pointer.createConstant(request.window))))
                { event.ready.tryAcquire(1, TimeUnit.SECONDS); continue; }
                try { capture(parent, request, requested, refresh, event, device, output.getChannel()); }
                catch (IOException error)
                {
                    if (requested.compareAndSet(request, null))
                    {
                        byte[] text = error.toString().getBytes(StandardCharsets.UTF_8);
                        int count = Math.min(text.length, 8192);
                        ByteBuffer header = header(request, -1, 0, count);
                        while (header.hasRemaining()) output.getChannel().write(header);
                        output.write(text, 0, count);
                    }
                }
            }
            java.lang.ref.Reference.reachabilityFence(event);
        }
        finally { DavinciWinrt.Runtime.LIB.RoUninitialize(); }
    }

    private static void capture(ProcessHandle parent, Request request, AtomicReference<Request> requested,
        AtomicBoolean refresh, DavinciWinrtEvent event, DavinciWgcPixels device, WritableByteChannel output) throws IOException, InterruptedException
    {
        HWND window = new HWND(Pointer.createConstant(request.window));
        try (DavinciWgcPixels pixels = new DavinciWgcPixels(request.width, request.height, device);
             DavinciWinrt factory = DavinciWinrt.factory("Windows.Graphics.Capture.GraphicsCaptureItem", "3628e81b-3cac-4c60-b7f4-23ce0e0c3356");
             DavinciWinrt item = factory.object(3, window, new Guid.GUID("79c3f95b-31f7-4ec2-a464-632ef5d30760"));
             DavinciWinrt pools = DavinciWinrt.factory("Windows.Graphics.Capture.Direct3D11CaptureFramePool", "589b103f-6bbc-5df5-a991-02e28b3b66d5"))
        {
            long size;
            try (Memory dimensions = new Memory(8)) { item.call(7, dimensions); size = dimensions.getLong(0); }
            while (parent.isAlive() && requested.get() == request && User32.INSTANCE.IsWindow(window))
            {
                refresh.set(false);
                try (DavinciWinrt pool = pools.object(6, pixels.winrt.pointer, 87, 2, size); Memory token = new Memory(8))
                {
                    pool.call(8, event.pointer, token);
                    DavinciWinrt session = null;
                    try
                    {
                        session = DavinciWgcControl.start(pool, item);
                        while (parent.isAlive() && requested.get() == request && User32.INSTANCE.IsWindow(window))
                        {
                            event.ready.tryAcquire(1, TimeUnit.SECONDS);
                            event.ready.drainPermits();
                            if (requested.get() != request || refresh.getAndSet(false)) break;
                            try (DavinciWinrt frame = pool.object(7))
                            {
                                if (frame == null) continue;
                                try { pixels.write(frame, window, new Frame(output, request)); }
                                finally { frame.dispose(); }
                            }
                        }
                    }
                    finally
                    {
                        pool.call(9, token.getLong(0));
                        if (session != null) { session.dispose(); session.close(); }
                        pool.dispose();
                    }
                }
            }
        }
    }

    private static ByteBuffer header(Request request, int width, int height, int count)
    {
        return ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN).putInt(DavinciWgcWire.MAGIC)
            .putLong(request.generation).putInt(width).putInt(height).putInt(count).flip();
    }

    /** Header is written only after D3D readback succeeded and the first BGRA bytes are ready. */
    private static final class Frame implements WritableByteChannel
    {
        private final WritableByteChannel output;
        private final Request request;
        private boolean started;
        private Frame(WritableByteChannel output, Request request) { this.output = output; this.request = request; }
        @Override public int write(ByteBuffer pixels) throws IOException
        {
            if (!this.started)
            {
                ByteBuffer header = header(this.request, this.request.width, this.request.height,
                    Math.multiplyExact(Math.multiplyExact(this.request.width, this.request.height), 4));
                while (header.hasRemaining()) this.output.write(header);
                this.started = true;
            }
            return this.output.write(pixels);
        }
        @Override public boolean isOpen() { return this.output.isOpen(); }
        @Override public void close() {} // The service owns the shared pipe.
    }
}
