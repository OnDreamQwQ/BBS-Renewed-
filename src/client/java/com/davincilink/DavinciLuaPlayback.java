package com.davincilink;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Free's bound Fusion calls wait for playback to end; keep that wait separate from a dead peer. */
final class DavinciLuaPlayback
{
    private static Path published;
    private static boolean wasPlaying;
    private static long refreshAt;

    private DavinciLuaPlayback() {}

    static synchronized void publish(boolean playing)
    {
        if (DavinciLuaInstall.stop == null) return;
        Path target = DavinciLuaInstall.stop.resolveSibling("playback.json");
        long now = System.currentTimeMillis();
        boolean dragging = DavinciTabInput.dragging;
        if (target.equals(published) && playing == wasPlaying && dragging == DavinciTabInput.published
            && (!(playing || dragging) || now < refreshAt)) return;
        String state = "{\"pid\":" + ProcessHandle.current().pid() + ",\"playing\":" + playing
            + ",\"dragging\":" + dragging + ",\"validUntil\":" + (now + 2000) + "}";
        try
        {
            Path temporary = target.resolveSibling("playback.tmp");
            Files.writeString(temporary, state);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            published = target;
            wasPlaying = playing;
            DavinciTabInput.published = dragging;
            refreshAt = now + 500;
        }
        catch (IOException error) { throw new IllegalStateException("Cannot publish Free playback state", error); }
    }
}
