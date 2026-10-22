package com.davincilink;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLConnection;
import java.nio.file.Path;

/** Explicit resource origin for repeated hot updates; each extracted runtime pins one origin. */
public final class DavinciRuntimeAssets
{
    private static volatile URI selected;
    private static final ThreadLocal<URI> PINNED = new ThreadLocal<>();

    private DavinciRuntimeAssets() {}

    public static void use(Path path) throws IOException
    {
        URI candidate = path.toRealPath().toUri();
        try (InputStream input = stream(candidate, "bbs_link.py")) { input.read(); }
        selected = candidate;
    }

    private static URI origin() throws IOException
    {
        URI pinned = PINNED.get();
        if (pinned != null) return pinned;
        if (selected != null) return selected;
        try { return DavinciRuntimeAssets.class.getProtectionDomain().getCodeSource().getLocation().toURI(); }
        catch (URISyntaxException error) { throw new IOException("Invalid Resolve resource origin", error); }
    }

    public static Pinned pin() throws IOException
    {
        URI previous = PINNED.get();
        PINNED.set(origin());
        return new Pinned(previous);
    }

    static InputStream open(String name) throws IOException
    {
        return stream(origin(), name);
    }

    private static InputStream stream(URI origin, String name) throws IOException
    {
        String path = "assets/bbs/davinci/" + name;
        URI resource = origin.getPath().endsWith(".jar")
            ? URI.create("jar:" + origin + "!/" + path) : origin.resolve(path);
        if (origin.getPath().endsWith("/build/classes/java/client/")
            || origin.getPath().endsWith("/build/classes/java/main/"))
            resource = origin.resolve("../../../resources/main/" + path);
        URLConnection connection = resource.toURL().openConnection();
        connection.setUseCaches(false);
        return connection.getInputStream();
    }

    public static final class Pinned implements AutoCloseable
    {
        private final URI previous;

        private Pinned(URI previous) { this.previous = previous; }

        @Override
        public void close()
        {
            if (this.previous == null) PINNED.remove();
            else PINNED.set(this.previous);
        }
    }
}
