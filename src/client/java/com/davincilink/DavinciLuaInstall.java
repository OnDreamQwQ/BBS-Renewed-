package com.davincilink;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Free 21.1 uses an in-application Lua script and an external, ordinary Python process. */
final class DavinciLuaInstall
{
    static Path config;
    static String token;
    static Path stop;
    private DavinciLuaInstall() {}

    static synchronized void install(Path scripts, int port) throws IOException
    {
        if (token == null) token = UUID.randomUUID().toString();
        Path runtime = scripts.resolveSibling("BBSLink-" + port).resolve("runtime");
        Path mailbox = runtime.resolveSibling("mailbox-" + ProcessHandle.current().pid());
        Files.createDirectories(runtime);
        Files.createDirectories(mailbox);
        for (String name : new String[] {"bbs_json.lua", "bbs_objects.lua", "bbs_mailbox.lua",
            "bbs_lua_proxy.py", "bbs_lua_client.py", "LICENSE.resolve-lua-mcp.txt"})
            copy("/assets/bbs/davinci/lua/" + name, runtime.resolve(name));
        copy("/assets/bbs/davinci/bbs_link.py", runtime.resolve("bbs_link.py"));
        DavinciViewerDefaults.install(runtime);
        String appdata = System.getenv().getOrDefault("APPDATA", System.getProperty("user.home"));
        Path profiles = Path.of(System.getProperty("davincilink.profiles", Path.of(appdata,
            "Blackmagic Design", "DaVinci Resolve", "Support", "Fusion", "Profiles").toString()));
        JsonObject settings = new JsonObject();
        settings.addProperty("runtime", unix(runtime));
        settings.addProperty("mailbox", unix(mailbox));
        settings.addProperty("profiles", unix(profiles));
        settings.addProperty("token", token);
        settings.addProperty("port", port);
        config = runtime.resolveSibling("config.json");
        write(config, settings.toString());
        stop = mailbox.resolve("stop-" + token);
        String prefix = "Global.BBSLink" + port;
        String starter = "-- Written by BBS. Run from Workspace > Scripts, never from the Console.\n"
            + "local run = assert(loadfile(" + lua(unix(runtime.resolve("bbs_mailbox.lua"))) + "))()\n"
            + "run(resolve, {runtime=" + lua(unix(runtime)) + ", mailbox=" + lua(unix(mailbox))
            + ", prefix=" + lua(prefix) + ", token=" + lua(token) + "})\n";
        Path utility = scripts.resolve("Utility");
        Files.createDirectories(utility);
        write(utility.resolve("BBS Link Free" + (port == DavinciScriptInstall.DEFAULT_PORT ? "" : " " + port) + ".lua"), starter);
    }

    private static void copy(String resource, Path target) throws IOException
    {
        try (InputStream stream = DavinciResources.open(resource.substring("/assets/bbs/davinci/".length())))
        {
            if (stream == null) throw new IOException("Missing BBS Lua adapter resource: " + resource);
            write(target, new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static void write(Path target, String value) throws IOException
    {
        if (!Files.isRegularFile(target) || !Files.readString(target).equals(value)) Files.writeString(target, value);
    }

    private static String unix(Path path) { return path.toAbsolutePath().toString().replace('\\', '/'); }

    private static String lua(String value)
    {
        String equals = "";
        while (value.contains("]" + equals + "]")) equals += "=";
        return "[" + equals + "[" + value + "]" + equals + "]";
    }
}
