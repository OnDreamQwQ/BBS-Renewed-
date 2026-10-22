package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.actions.types.GuiRecordingClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.film.FrameOverlays;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.clips.actions.UIRecordedMenuClip;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/** Render-driven menus, attached to the same take and undo operation as the replay channels. */
public final class PlayerActionRecording
{
    private static ValueBoolean enabled;
    private static Recorder owner;
    private static final IdentityHashMap<Recorder, List<GuiRecordingClip>> TAKES = new IdentityHashMap<>();
    private static GuiRecordingWriter writer;
    private static GuiRecordingClip clip;
    private static Object screen;
    private static int width, height;
    private static long lastCapture, frameTime;
    private static boolean failed;

    static
    {
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((mc, screen, width, height) ->
        {
            if (screen instanceof UIScreen) return;
            var prepare = net.minecraft.resources.Identifier.fromNamespaceAndPath("bbs", "prepare_menu_recording");
            var capture = net.minecraft.resources.Identifier.fromNamespaceAndPath("bbs", "capture_menu");
            var event = net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.beforeExtract(screen);
            event.addPhaseOrdering(prepare, capture);
            event.register(prepare, (s, graphics, x, y, delta) ->
            {
                GuiPassCapture.beginFrame();
                beforeFrame();
            });
        });
    }

    private PlayerActionRecording() {}

    public static void beforeFrame()
    {
        frameTime = System.nanoTime();
        if (writer != null && GuiPassCapture.failure() != null) captureFailed(GuiPassCapture.failure());
        if (enabled == null)
        {
            BBSMod.setupConfig(Icons.FILM, "player_actions", BBSMod.getSettingsPath("player_actions.json"), builder ->
            {
                builder.category("recording");
                enabled = builder.getBoolean("record_menus", true);
                PlayerViewRecording.configure(builder);
                PlayerSwingRecording.configure(builder);
                HudRecording.configure(builder);
            });
            registerUI();
            FrameOverlays.register(GuiRecordingPlayback::render);
        }
        Recorder current = BBSModClient.getFilms().getRecorder();
        if (owner != current)
        {
            if (owner != null) stop(owner);
            owner = current;
            failed = false;
            if (current != null)
            {
                GuiRecordingClock.begin(current);
            }
        }
        if (current != null && !current.hasNotStarted() && current.getTick() >= current.aufnahmeAb)
        {
            GuiRecordingClock.frame(current);
            PlayerViewRecording.frame(current);
            PlayerSwingRecording.frame(current);
            HudRecording.frame(current);
        }
        if (current == null || current.hasNotStarted() || current.getTick() < current.aufnahmeAb || !enabled.get() || failed)
        {
            if (writer != null) closeMenu(current == null ? clip.tick.get() : current.getTick());
            else if (current != null) GuiPassCapture.setSink(null);
            return;
        }
        var mc = Minecraft.getInstance();
        clipsFor(current);
        Object next = mc.gui.screen() instanceof UIScreen ? null : mc.gui.screen();
        if (next != screen || mc.getWindow().getWidth() != width || mc.getWindow().getHeight() != height)
        {
            closeMenu(current.getTick());
            screen = next;
            width = mc.getWindow().getWidth();
            height = mc.getWindow().getHeight();
        }
        if (next != null && writer == null)
        {
            writer = new GuiRecordingWriter();
            clip = new GuiRecordingClip();
            clip.source.set(writer.source);
            clip.tick.set(current.getTick());
            clip.title.set(mc.gui.screen().getTitle().getString());
            TAKES.get(current).add(clip);
        }
        GuiPassCapture.setSink(PlayerActionRecording::capture);
    }

    public static void registerUI()
    {
        UIClip.register(GuiRecordingClip.class, UIRecordedMenuClip::new);
        UIClip.register(mchorse.bbs_mod.actions.types.HudRecordingClip.class, mchorse.bbs_mod.ui.film.clips.actions.UIRecordedHudClip::new);
        UIClip.register(mchorse.bbs_mod.actions.types.PlayerViewClip.class, mchorse.bbs_mod.ui.film.clips.actions.UIPlayerViewClip::new);
    }

    private static void capture(GuiPassCapture.Frame frame)
    {
        if (owner == null || writer == null) return;
        long now = frameTime;
        if (now - lastCapture < 50_000_000L) return;
        lastCapture = now - lastCapture >= 100_000_000L ? now : lastCapture + 50_000_000L;
        try
        {
            float tick = owner.getTick() + Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
            writer.capture(frame, tick - clip.tick.get());
        }
        catch (Throwable error)
        {
            failed = true;
            closeMenu(owner.getTick());
            report(error);
        }
    }

    static boolean captureDue() { return writer == null || frameTime - lastCapture >= 50_000_000L; }

    private static void closeMenu(int tick)
    {
        GuiPassCapture.setSink(null);
        if (writer != null)
        {
            clip.duration.set(Math.max(1, tick - clip.tick.get()));
            if (writer.frameCount() == 0 && owner != null) TAKES.get(owner).remove(clip);
            writer.finish().whenComplete((unused, error) -> { if (error != null) report(error); });
        }
        writer = null;
        clip = null;
        screen = null;
        lastCapture = 0;
    }

    public static void stop(Recorder recorder)
    {
        if (recorder == owner)
        {
            GuiRecordingClock.finish(recorder);
            PlayerViewRecording.stop(recorder);
            PlayerSwingRecording.stop(recorder);
            HudRecording.stop(recorder);
            closeMenu(recorder.getTick());
            if (recorder.hasNotStarted() || recorder.getTick() < recorder.aufnahmeAb) TAKES.remove(recorder);
            owner = null;
        }
    }

    static void captureFailed(Throwable error)
    {
        failed = true;
        if (owner != null) closeMenu(owner.getTick());
        else GuiPassCapture.setSink(null);
        report(error);
    }

    public static void endFrame()
    {
        GuiRecordingPlayback.endFrame();
    }

    public static void apply(Recorder recorder, Replay replay, Film film)
    {
        film.inventory.fromData(recorder.inventory.toData());
        PlayerViewRecording.apply(recorder, replay, film);
        PlayerSwingRecording.apply(recorder, replay);
        HudRecording.apply(recorder, replay);
        List<GuiRecordingClip> clips = TAKES.remove(recorder);
        if (clips == null) return;
        mchorse.bbs_mod.actions.types.RecordedPlayerActions.replaceMenus(replay.actions, clips,
            Math.max(recorder.initialTick, recorder.aufnahmeAb));
    }

    private static List<GuiRecordingClip> clipsFor(Recorder recorder)
    {
        List<GuiRecordingClip> clips = TAKES.get(recorder);
        if (clips == null)
        {
            clips = new ArrayList<>();
            TAKES.put(recorder, clips);
        }
        return clips;
    }

    private static void report(Throwable error)
    {
        org.apache.logging.log4j.LogManager.getLogger("bbs/menu-recording").error("Recorded menu failed", error);
        Minecraft.getInstance().execute(() ->
        {
            Minecraft.getInstance().gui.hud.setOverlayMessage(Component.literal("Menu recording failed: " + error.getMessage()), false);
        });
    }
}
