package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.types.PlayerViewClip;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.SettingsBuilder;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;

/** Client-only view changes are recorded even when no menu is open. */
public final class PlayerViewRecording
{
    private static ValueBoolean enabled, camera;
    private static final IdentityHashMap<Recorder, List<PlayerViewClip>> TAKES = new IdentityHashMap<>();
    private static final java.util.Set<Recorder> FAILED = java.util.Collections.newSetFromMap(new java.util.WeakHashMap<>());

    private PlayerViewRecording() {}

    static PlayerViewClip current(Recorder recorder)
    {
        var clips = TAKES.get(recorder);
        return clips == null || clips.isEmpty() ? null : clips.getLast();
    }

    static void configure(SettingsBuilder builder)
    {
        enabled = builder.getBoolean("record_player_view", true);
        camera = builder.getBoolean("create_player_camera", true);
    }

    public static void frame(Recorder recorder)
    {
        if (enabled == null || !enabled.get() || FAILED.contains(recorder)) return;
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || recorder.hasNotStarted() || recorder.tick < recorder.aufnahmeAb) return;
        List<PlayerViewClip> clips = TAKES.computeIfAbsent(recorder, ignored -> new ArrayList<>());
        String perspective = mc.options.getCameraType().name();
        Pose body = player.isDeadOrDying() ? Pose.DYING : player.isPassenger() ? Pose.SITTING : player.getPose();
        String pose = body == Pose.STANDING || body == Pose.CROUCHING || body == Pose.SWIMMING
            || body == Pose.FALL_FLYING ? "" : body.name();
        String bed = player.getBedOrientation() == null ? "SOUTH" : player.getBedOrientation().name();
        float distance = player.getScale() * (float) player.getAttributeValue(Attributes.CAMERA_DISTANCE);
        if (player.getVehicle() instanceof net.minecraft.world.entity.LivingEntity vehicle)
            distance = Math.max(distance, vehicle.getScale() * (float) vehicle.getAttributeValue(Attributes.CAMERA_DISTANCE));
        PlayerViewClip clip = clips.isEmpty() ? null : clips.getLast();
        if (clip == null || !clip.perspective.get().equals(perspective) || !clip.pose.get().equals(pose)
            || !clip.bedDirection.get().equals(bed) || clip.hideHud.get() != mc.gui.hud.isHidden()
            || Math.abs(clip.distance.get() - distance) > .0001F || Math.abs(clip.recordedScale.get() - player.getScale()) > .0001F
            || !clip.appearance.signature.get().equals(PlayerAppearance.signature()))
        {
            if (clip != null) clip.duration.set(Math.max(1, recorder.tick - clip.tick.get()));
            clip = new PlayerViewClip();
            clip.tick.set(clips.isEmpty() ? Math.max(recorder.initialTick, recorder.aufnahmeAb) : recorder.tick);
            clip.perspective.set(perspective);
            clip.pose.set(pose);
            clip.recordedPose.set(pose);
            clip.recordedScale.set(player.getScale());
            clip.bedDirection.set(bed);
            clip.hideHud.set(mc.gui.hud.isHidden());
            clip.recordedSwings.set(PlayerSwingRecording.enabled());
            clip.distance.set(distance);
            try { PlayerAppearance.record(clip); }
            catch (RuntimeException error)
            {
                FAILED.add(recorder);
                TAKES.remove(recorder);
                org.apache.logging.log4j.LogManager.getLogger("bbs/player-view").error("Player view recording failed; previous view clips retained", error);
                mc.gui.hud.setOverlayMessage(net.minecraft.network.chat.Component.literal("Player view recording failed: " + error.getMessage()), false);
                return;
            }
            clip.title.set(switch (perspective)
            {
                case "THIRD_PERSON_BACK" -> "Third person (back)";
                case "THIRD_PERSON_FRONT" -> "Third person (front)";
                default -> "First person";
            } + (pose.isEmpty() ? "" : " / " + pose.toLowerCase(java.util.Locale.ROOT).replace('_', ' ')));
            clips.add(clip);
        }
        float tick = recorder.tick - clip.tick.get();
        PlayerHudClock.record(clip, tick);
        PlayerVehicleHud.record(clip, tick);
        for (int endpoint = 0; endpoint < 2; endpoint++)
        {
            float delta = mc.isPaused() ? mc.getDeltaTracker().getGameTimeDeltaPartialTick(false) : endpoint;
            float[] dimensions = mchorse.bbs_mod.camera.clips.misc.VanillaPlayerCamera.recordedDimensions(delta);
            sample(clip.eye, tick + endpoint, dimensions[0]);
            sample(clip.fieldOfView, tick + endpoint, dimensions[1]);
            sample(clip.handFieldOfView, tick + endpoint, dimensions[2]);
            sample(clip.walk, tick + endpoint, player.avatarState().getBackwardsInterpolatedWalkDistance(delta));
            sample(clip.bob, tick + endpoint, player.avatarState().getInterpolatedBob(delta));
        }
        clip.duration.set(Math.max(1, recorder.tick - clip.tick.get() + 1));
    }

    private static void sample(mchorse.bbs_mod.utils.keyframes.KeyframeChannel<Double> channel, float tick, double value)
    {
        int key = channel.insert(tick, value);
        channel.get(key).getInterpolation().setInterp(mchorse.bbs_mod.utils.interps.Interpolations.LINEAR);
    }

    static void stop(Recorder recorder)
    {
        if (recorder.hasNotStarted()) { TAKES.remove(recorder); return; }
        frame(recorder);
        var clips = TAKES.get(recorder);
        if (clips != null && !clips.isEmpty())
        {
            clips.getLast().duration.set(Math.max(1, recorder.tick - clips.getLast().tick.get()));
            for (var clip : clips) simplify(clip);
        }
    }

    private static void simplify(mchorse.bbs_mod.settings.values.core.ValueGroup group)
    {
        for (var value : group.getAll())
            if (value instanceof mchorse.bbs_mod.utils.keyframes.KeyframeChannel<?> channel) channel.simplify();
            else if (value instanceof mchorse.bbs_mod.settings.values.core.ValueGroup child) simplify(child);
    }

    static void apply(Recorder recorder, Replay replay, Film film)
    {
        if (FAILED.remove(recorder)) { TAKES.remove(recorder); return; }
        var clips = TAKES.remove(recorder);
        if (clips == null) return;
        int start = Math.max(recorder.initialTick, recorder.aufnahmeAb);
        for (Clip old : List.copyOf(replay.actions.get()))
        {
            if (!(old instanceof PlayerViewClip)) continue;
            if (old.tick.get() >= start) replay.actions.remove(old);
            else if (old.tick.get() + old.duration.get() > start) old.duration.set(start - old.tick.get());
        }
        for (var clip : clips)
        {
            Clip copy = clip.copy();
            copy.layer.set(replay.actions.findFreeLayer(copy));
            replay.actions.addClip(copy);
        }
        if (camera == null || !camera.get() || clips.isEmpty()) return;
        // Keep user-authored cameras. A take with no tracker gets a normal, fully editable tracker.
        for (var clip : film.camera.get())
            if (clip instanceof mchorse.bbs_mod.camera.clips.modifiers.TrackerClip tracker
                && tracker.selector.get() == recorder.exception && tracker.isInside(start))
            {
                if (tracker.get("recorded_view") instanceof ValueBoolean automatic && automatic.get())
                    tracker.duration.set(Math.max(1, recorder.tick - tracker.tick.get()));
                return;
            }
        var type = mchorse.bbs_mod.BBSMod.getFactoryCameraClips();
        Clip created = type.create(mchorse.bbs_mod.resources.Link.bbs("tracker"));
        if (!(created instanceof mchorse.bbs_mod.camera.clips.modifiers.TrackerClip tracker))
            throw new IllegalStateException("Player recording requires the tracker camera factory");
        tracker.selector.set(recorder.exception);
        tracker.showHand.set(true);
        tracker.showHud.set(true);
        tracker.tick.set(start);
        tracker.duration.set(Math.max(1, recorder.tick - start));
        tracker.title.set("Recorded player camera");
        ((ValueBoolean) tracker.get("recorded_view")).set(true);
        tracker.layer.set(film.camera.findFreeLayer(tracker));
        film.camera.addClip(tracker);
    }
}
