package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.interps.Interpolations;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/** Record the actual local SwingState, including air attacks that the server never reports. */
public final class PlayerSwingRecording
{
    private static ValueBoolean enabled;
    private static final IdentityHashMap<Recorder, Take> TAKES = new IdentityHashMap<>();
    private static final class Take
    {
        final List<SwipeActionClip> clips = new ArrayList<>();
        LivingEntity.SwingDescription description;
        SwipeActionClip active;
    }

    private PlayerSwingRecording() {}
    static void configure(SettingsBuilder builder) { enabled = builder.getBoolean("record_hand_swings", true); }
    static boolean enabled() { return enabled != null && enabled.get(); }

    public static void frame(Recorder recorder)
    {
        if (enabled == null || !enabled.get() || recorder.hasNotStarted() || recorder.tick < recorder.aufnahmeAb) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Take take = TAKES.computeIfAbsent(recorder, ignored -> new Take());
        var description = mc.player.getCurrentSwing();
        float time = recorder.tick + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        if (description != take.description)
        {
            close(take, time);
            take.description = description;
            if (description != null)
            {
                var clip = new SwipeActionClip();
                clip.tick.set(recorder.tick);
                clip.title.set(description.hand() == net.minecraft.world.InteractionHand.OFF_HAND ? "Offhand swing" : "Hand swing");
                var data = clip.recorded();
                data.recorded.set(true);
                data.hand.set(description.hand().name());
                data.animation.set(description.animation().type().name());
                data.baseDuration.set(description.animation().duration());
                data.duration.set(description.durationTicks());
                take.active = clip;
                take.clips.add(clip);
            }
        }
        if (take.active == null) return;
        var progress = take.active.recorded().progress;
        int key = progress.insert(time - take.active.tick.get(), (double) mc.player.getSwingAnimation(
            mc.getDeltaTracker().getGameTimeDeltaPartialTick(false)));
        progress.get(key).getInterpolation().setInterp(Interpolations.LINEAR);
        take.active.duration.set(Math.max(1, (int) Math.ceil(time - take.active.tick.get())));
    }

    private static void close(Take take, float time)
    {
        if (take.active != null)
        {
            var clip = take.active;
            clip.duration.set(Math.max(1, (int) Math.ceil(time - clip.tick.get())));
        }
        take.active = null;
    }

    static void stop(Recorder recorder)
    {
        if (recorder.hasNotStarted()) { TAKES.remove(recorder); return; }
        var take = TAKES.get(recorder);
        if (take != null) close(take, recorder.tick);
    }

    static void apply(Recorder recorder, Replay replay)
    {
        Take take = TAKES.remove(recorder);
        if (take == null) return;
        int start = Math.max(recorder.initialTick, recorder.aufnahmeAb);
        for (var old : List.copyOf(replay.actions.get()))
            if (old instanceof SwipeActionClip)
            {
                if (old.tick.get() >= start) replay.actions.remove(old);
                else if (old.tick.get() + old.duration.get() > start) old.duration.set(start - old.tick.get());
            }
        for (var clip : take.clips)
        {
            var copy = clip.copy();
            copy.layer.set(replay.actions.findFreeLayer(copy));
            replay.actions.addClip(copy);
        }
    }
}
