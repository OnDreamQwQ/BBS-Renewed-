package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.HudRecordingClip;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import net.minecraft.client.Minecraft;
import java.nio.file.Files;
import java.util.*;

/** A take owns its HUD intervals, including a retake which contains no overlay. */
public final class HudRecording
{
    private record Capture(GuiRecordingWriter writer, HudRecordingClip clip, List<HudTextFrames.Frame> texts) {}
    private static ValueBoolean enabled;
    private static Recorder owner;
    private static final Map<Recorder, List<HudRecordingClip>> TAKES = new IdentityHashMap<>();
    private static final Map<String, Capture> OPEN = new LinkedHashMap<>();
    private static long lastCapture;
    private static boolean failed;
    private static boolean sampleFrame;
    private static long frameTime;

    private HudRecording() {}

    static void configure(mchorse.bbs_mod.settings.SettingsBuilder builder)
    {
        enabled = builder.getBoolean("record_hud", true);
    }

    static void frame(Recorder recorder)
    {
        if (owner != recorder)
        {
            if (owner != null) stop(owner);
            owner = recorder;
            failed = false;
        }
        if (active()) TAKES.computeIfAbsent(recorder, unused -> new ArrayList<>());
    }

    static boolean active()
    {
        return owner != null && enabled != null && enabled.get() && !failed
            && !owner.hasNotStarted() && owner.getTick() >= owner.aufnahmeAb;
    }

    static void beginFrame()
    {
        frameTime = System.nanoTime();
        sampleFrame = active() && frameTime - lastCapture >= 50_000_000L;
    }
    static boolean observing() { return active() && sampleFrame; }
    public static void filterPlayback() { HudPlaybackFiltering.filter(); }
    public static void extractHud(net.minecraft.client.gui.GuiGraphicsExtractor graphics, Runnable draw) { HudPlaybackFiltering.extract(graphics, draw); }

    public static void beforeGui()
    {
        if (!observing()) return;
        long now = frameTime;
        lastCapture = now - lastCapture >= 100_000_000L ? now : lastCapture + 50_000_000L;
        try
        {
            var mc = Minecraft.getInstance();
            var groups = new LinkedHashMap<>(HudCaptureScopes.CAPTURED);
            var state = ((mchorse.bbs_mod.mixin.client.GuiRenderStateAccessor) mc.gui).bbs$getGuiRenderState();
            var other = HudCaptureScopes.remaining(state);
            if (other != null) groups.put("hud", other);
            int tick = owner.getTick();
            float time = tick + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            for (String kind : List.copyOf(OPEN.keySet())) if (!groups.containsKey(kind)) close(kind, tick);
            for (var entry : groups.entrySet())
            {
                Capture capture = OPEN.get(entry.getKey());
                if (capture == null)
                {
                    var writer = new GuiRecordingWriter();
                    var clip = new HudRecordingClip();
                    clip.kind.set(entry.getKey());
                    String kind = entry.getKey();
                    clip.title.set(kind.startsWith("toast") ? "Recorded notification" : kind.startsWith("hud/") ? "HUD: " + kind.substring(4)
                        : kind.equals("chat") ? "Recorded chat" : kind.equals("debug") ? "Recorded debug HUD" : "Recorded HUD");
                    clip.tick.set(tick);
                    clip.source.set(writer.source);
                    capture = new Capture(writer, clip, new ArrayList<>());
                    OPEN.put(entry.getKey(), capture);
                    TAKES.get(owner).add(clip);
                }
                float relative = time - capture.clip.tick.get();
                boolean semantic = entry.getKey().equals("chat") || entry.getKey().startsWith("toast");
                capture.texts.add(HudTextFrames.capture(capture.clip, semantic ? entry.getValue().elements() : List.of(), relative));
                capture.writer.capture(HudPassCapture.render(entry.getValue().pixels(), entry.getKey()), relative);
            }
        }
        catch (Throwable error)
        {
            failed = true;
            for (String kind : List.copyOf(OPEN.keySet())) close(kind, owner.getTick());
            report(error);
        }
    }

    private static void close(String kind, int tick)
    {
        Capture capture = OPEN.remove(kind);
        if (capture == null) return;
        capture.clip.duration.set(Math.max(1, tick - capture.clip.tick.get()));
        try
        {
            var directory = BBSMod.getAssetsPath(capture.writer.source).toPath();
            var temporary = directory.resolve("text-frames.json.tmp");
            Files.writeString(temporary, new com.google.gson.Gson().toJson(capture.texts));
            Files.move(temporary, directory.resolve("text-frames.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        catch (Throwable error) { report(error); }
        capture.writer.finish().whenComplete((unused, error) -> { if (error != null) report(error); });
    }

    static void stop(Recorder recorder)
    {
        if (owner != recorder) return;
        for (String kind : List.copyOf(OPEN.keySet())) close(kind, recorder.getTick());
        owner = null;
        lastCapture = 0;
    }

    static void apply(Recorder recorder, Replay replay)
    {
        var clips = TAKES.remove(recorder);
        if (clips == null) return;
        int start = Math.max(recorder.initialTick, recorder.aufnahmeAb);
        if (replay.get("recorded_hud") == null) replay.add(new ValueBoolean("recorded_hud", false));
        ((ValueBoolean) replay.get("recorded_hud")).set(true);
        for (var old : List.copyOf(replay.actions.get()))
        {
            if (!(old instanceof HudRecordingClip)) continue;
            if (old.tick.get() >= start) replay.actions.remove(old);
            else if (old.tick.get() + old.duration.get() > start) old.duration.set(start - old.tick.get());
        }
        for (var clip : clips)
        {
            var copy = clip.copy();
            copy.layer.set(replay.actions.findFreeLayer(copy));
            replay.actions.addClip(copy);
        }
    }

    private static void report(Throwable error)
    {
        org.apache.logging.log4j.LogManager.getLogger("bbs/hud-recording").error("HUD recording failed", error);
        Minecraft.getInstance().execute(() -> Minecraft.getInstance().gui.hud.setOverlayMessage(
            net.minecraft.network.chat.Component.literal("HUD recording failed: " + error.getMessage()), false));
    }
}
