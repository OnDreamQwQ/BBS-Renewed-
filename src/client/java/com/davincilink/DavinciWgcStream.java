package com.davincilink;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** One pipe reader routes complete generations into capture-owned buffers, without an extra frame copy. */
final class DavinciWgcStream
{
    private static DavinciWgcStream shared;
    private final Process process;
    private final DataInputStream input;
    private final DataOutputStream command;
    private Client current;
    private long generation;

    static
    {
        Runtime.getRuntime().addShutdownHook(new Thread(() ->
        {
            synchronized (DavinciWgcStream.class) { if (shared != null) shared.process.destroy(); }
        }, "davincilink-wgc-stream-stop"));
    }

    static synchronized DavinciFrameSource open(String hwnd, int width, int height) throws IOException
    {
        if (shared == null || !shared.process.isAlive()) shared = new DavinciWgcStream();
        return shared.select(Long.parseUnsignedLong(hwnd), width, height);
    }

    private DavinciWgcStream() throws IOException
    {
        this.process = DavinciWgcWire.launch();
        this.input = new DataInputStream(this.process.getInputStream());
        this.command = new DataOutputStream(this.process.getOutputStream());
        Thread errors = new Thread(() ->
        {
            try (InputStream stream = this.process.getErrorStream())
            {
                String message = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
                if (!message.isBlank()) com.mojang.logging.LogUtils.getLogger().warn("[davincilink] WGC stream: {}", message);
            }
            catch (IOException error) { com.mojang.logging.LogUtils.getLogger().warn("[davincilink] WGC stderr", error); }
        }, "davincilink-wgc-stream-errors");
        errors.setDaemon(true);
        errors.start();
        Thread reader = new Thread(this::read, "davincilink-wgc-stream");
        reader.setDaemon(true);
        reader.start();
    }

    private synchronized Client select(long window, int width, int height) throws IOException
    {
        if (this.current != null) this.current.active = false;
        Client client = new Client(this, ++this.generation, width, height);
        this.current = client;
        this.notifyAll();
        try
        {
            this.command.writeByte(2);
            this.command.writeLong(client.generation);
            this.command.writeLong(window);
            this.command.writeInt(width);
            this.command.writeInt(height);
            this.command.flush();
        }
        catch (IOException error) { client.active = false; this.process.destroy(); throw error; }
        return client;
    }

    private void read()
    {
        try
        {
            while (true)
            {
                if (this.input.readInt() != DavinciWgcWire.MAGIC) throw new IOException("Invalid WGC frame header");
                long id = this.input.readLong();
                int width = this.input.readInt(), height = this.input.readInt(), count = this.input.readInt();
                if (width == -1)
                {
                    if (count < 0 || count > 8192) throw new IOException("Invalid WGC error length");
                    String failure = new String(this.input.readNBytes(count), StandardCharsets.UTF_8);
                    synchronized (this)
                    {
                        if (this.current != null && this.current.generation == id)
                        { this.current.failure = failure; this.current.active = false; this.notifyAll(); }
                    }
                    continue;
                }
                if (width <= 0 || height <= 0 || width > 16384 || height > 16384
                    || count != Math.multiplyExact(Math.multiplyExact(width, height), 4))
                    throw new IOException("Invalid WGC frame dimensions");
                Client target;
                byte[] destination;
                synchronized (this)
                {
                    target = this.current;
                    while (target != null && target.active && target == this.current && target.generation == id
                        && (target.destination == null || target.ready)) this.wait();
                    if (target == null || !target.active || target != this.current || target.generation != id
                        || target.width != width || target.height != height)
                        destination = null;
                    else destination = target.destination;
                }
                if (destination == null) { this.input.skipNBytes(count); continue; }
                this.input.readFully(destination);
                synchronized (this) { target.ready = true; this.notifyAll(); }
            }
        }
        catch (Exception error)
        {
            synchronized (this)
            {
                if (this.current != null) { this.current.failure = "WGC stream: " + error; this.current.active = false; }
                this.notifyAll();
            }
            this.process.destroy();
        }
    }

    static final class Client extends DavinciFrameSource
    {
        private final DavinciWgcStream service;
        private final long generation;
        private final int width, height;
        private byte[] destination;
        private boolean ready;

        private Client(DavinciWgcStream service, long generation, int width, int height)
        { this.service = service; this.generation = generation; this.width = width; this.height = height; }

        @Override boolean next(byte[] pixels) throws IOException
        {
            synchronized (this.service)
            {
                this.destination = pixels;
                this.ready = false;
                this.service.notifyAll();
                while (this.active && !this.ready) try { this.service.wait(); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IOException(error); }
                this.destination = null;
                return this.active && this.ready;
            }
        }

        void refresh() throws IOException
        {
            synchronized (this.service) { this.service.command.writeByte(1); this.service.command.flush(); }
        }

        @Override void stop()
        {
            synchronized (this.service)
            {
                this.active = false;
                if (this.service.current == this)
                {
                    this.service.current = null;
                    try { this.service.command.writeByte(0); this.service.command.flush(); }
                    catch (IOException error) { this.failure = error.toString(); }
                }
                this.service.notifyAll();
            }
        }

        @Override public void close() { this.stop(); }
    }
}
