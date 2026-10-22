package com.davincilink;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

/** Owns the external Free adapter, with a save/stop handshake before Resolve closes. */
final class DavinciLuaRuntime
{
    private static Process worker;
    private static ProcessHandle resolve;
    private static boolean stopping;
    private static volatile String failure = "";
    private DavinciLuaRuntime() {}

    static synchronized void ensure(ProcessHandle process)
    {
        if (process == null)
        {
            if (worker != null && !worker.isAlive()) stop();
            return;
        }
        try { start(process); }
        catch (IOException error)
        {
            if (!failure.equals(error.toString())) com.mojang.logging.LogUtils.getLogger().error("[davincilink] Free adapter: {}", error.toString());
            failure = error.toString();
        }
    }

    private static void start(ProcessHandle process) throws IOException
    {
        if (stopping || DavinciLuaInstall.config == null || !process.isAlive()) return;
        if (worker != null && worker.isAlive() && resolve != null && resolve.equals(process)) return;
        if (worker != null && !worker.isAlive())
            throw new IOException("BBS Link Free adapter exited with " + worker.exitValue() + "; see " + log());
        if (DavinciLinkClient.SERVER.connectionCount() > 0) return;
        if (worker != null) stop();
        Path binary = Path.of(process.info().command().orElseThrow(() -> new IOException("Cannot locate Resolve executable")));
        Path python = binary.resolveSibling("ResolvePython").resolve("ResolvePython.exe");
        if (!Files.isRegularFile(python))
            throw new IOException("BBS Link Free needs Resolve 21.1's bundled Python: " + python);
        Files.deleteIfExists(DavinciLuaInstall.stop);
        Path script = DavinciLuaInstall.config.resolveSibling("runtime").resolve("bbs_lua_client.py");
        worker = new ProcessBuilder(python.toString(), script.toString(), "--config", DavinciLuaInstall.config.toString(),
            "--parent", Long.toString(ProcessHandle.current().pid()), "--resolve", Long.toString(process.pid()))
            .redirectErrorStream(true).redirectOutput(log().toFile()).start();
        resolve = process;
        failure = "";
    }

    static String error()
    {
        if (!failure.isEmpty()) return failure;
        Process current = worker;
        if (current != null && !current.isAlive()) return "BBS Link Free adapter exited with " + current.exitValue() + "; see " + log();
        if (current != null && DavinciLinkClient.SERVER.connectionCount() == 0)
            return "Start Workspace > Scripts > BBS Link Free in Resolve to connect Free 21.1.";
        return "";
    }

    static synchronized void stop()
    {
        stopping = true;
        try
        {
            if (worker == null || !worker.isAlive()) return;
            Files.writeString(DavinciLuaInstall.stop, "stop\n");
            if (!worker.waitFor(10, TimeUnit.SECONDS))
            {
                failure = "BBS Link Free did not acknowledge shutdown; see " + log();
                worker.destroy();
                if (!worker.waitFor(2, TimeUnit.SECONDS)) worker.destroyForcibly();
                throw new IllegalStateException(failure);
            }
            // The Lua loop observes the deleted request before Resolve receives WM_CLOSE.
            Thread.sleep(100);
            if (worker.exitValue() != 0) throw new IOException("BBS Link Free stopped with exit " + worker.exitValue());
        }
        catch (IOException error) { failure = error.toString(); throw new IllegalStateException(error); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IllegalStateException(error); }
        finally { worker = null; resolve = null; stopping = false; }
    }

    private static Path log() { return DavinciLuaInstall.config.resolveSibling("free-link.log"); }
}
