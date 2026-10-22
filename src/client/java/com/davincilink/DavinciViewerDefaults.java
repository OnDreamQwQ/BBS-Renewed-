package com.davincilink;

import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;

/** Scope viewer defaults to the exact tab-owned Resolve, and keep helper modules out of its menu. */
final class DavinciViewerDefaults
{
    private static final java.lang.reflect.Field OWNER = ownerField();
    private static ProcessHandle previous;
    private static String ownerKey;
    private static volatile String failure = "";

    private DavinciViewerDefaults() {}

    private static java.lang.reflect.Field ownerField()
    {
        try
        {
            var field = DavinciScreen.class.getDeclaredField("resolve");
            field.setAccessible(true);
            return field;
        }
        catch (ReflectiveOperationException error) { throw new ExceptionInInitializerError(error); }
    }

    private static ProcessHandle owner()
    {
        try
        {
            ProcessHandle process = (ProcessHandle) OWNER.get(DavinciScreen.INSTANCE);
            return process != null && process.isAlive() ? process : null;
        }
        catch (IllegalAccessException error) { throw new IllegalStateException(error); }
    }

    static synchronized void metadata(JsonObject fields)
    {
        ProcessHandle process = owner();
        fields.addProperty("embedded", process != null);
        if (process == null) return;
        if (process != previous)
        {
            previous = process;
            ownerKey = ProcessHandle.current().pid() + "-" + process.pid() + "-"
                + process.info().startInstant().map(java.time.Instant::toEpochMilli).orElse(0L);
        }
        fields.addProperty("viewer_owner", ownerKey);
    }

    static void result(JsonObject fields)
    {
        if (owner() == null) return;
        failure = fields != null && fields.has("error") ? "Resolve viewer settings: " + fields.get("error").getAsString() : "";
        if (failure.isEmpty() && fields != null && fields.has("changed") && fields.get("changed").getAsBoolean()
            && com.sun.jna.Platform.isWindows()) DavinciWindowsSizing.request(0, 0);
    }

    static String error() { return owner() == null ? "" : failure; }

    static void install(Path runtime) throws java.io.IOException
    {
        try (DavinciRuntimeAssets.Pinned resources = DavinciRuntimeAssets.pin())
        {
            Files.createDirectories(runtime);
            for (String name : new String[] {"bbs_viewer_options.py", "bbs_timeline_read.py", "bbs_session_poll.py", "bbs_timeline_write.py", "bbs_wire.py", "bbs_drt.py", "bbs_native_move.py", "bbs_timecode.py", "bbs_reports.py"})
            {
                try (var input = DavinciResources.open(name))
                {
                    if (input == null) throw new java.io.IOException("Missing Resolve runtime module: " + name);
                    String source = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    Path target = runtime.resolve(name);
                    if (!Files.isRegularFile(target) || !Files.readString(target).equals(source)) Files.writeString(target, source);
                }
            }
        }
    }
}
