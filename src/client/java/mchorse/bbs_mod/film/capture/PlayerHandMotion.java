package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.actions.types.PlayerActionState;
import mchorse.bbs_mod.camera.clips.misc.TrackerClientClip;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.renderer.state.level.PlayerRenderState;
import net.minecraft.world.item.ItemStack;

/** Copy scalar native hand motion after extraction, before a tracker can replace it. */
public final class PlayerHandMotion
{
    private static Recorder owner;
    private static long next;
    private PlayerHandMotion() {}

    public static void record(PlayerRenderState state, float delta, boolean tracked)
    {
        Recorder recorder = BBSModClient.getFilms().getRecorder();
        if (recorder != owner) { owner = recorder; next = 0; }
        if (recorder == null || tracked || !state.hasPlayer || state.avatarRenderState == null) return;
        var clip = PlayerViewRecording.current(recorder);
        if (clip == null) return;
        long now = System.nanoTime();
        if (now < next) return;
        next = now + 50_000_000L;
        var hands = state.firstPersonHandsAndItems;
        var data = clip.hands;
        float time = recorder.tick - clip.tick.get() + delta;
        sample(data.pitchLag, time, hands.viewXRot - hands.xBob);
        sample(data.yawLag, time, hands.viewYRot - hands.yBob);
        sample(data.main, time, hands.mainHandHeight);
        sample(data.oldMain, time, hands.oldMainHandHeight);
        sample(data.off, time, hands.offHandHeight);
        sample(data.oldOff, time, hands.oldOffHandHeight);
        item(data.mainItem, time, hands.mainHandItem);
        item(data.offItem, time, hands.offHandItem);
    }

    private static void sample(KeyframeChannel<Double> channel, float tick, double value)
    {
        int key = channel.insert(tick, value);
        channel.get(key).getInterpolation().setInterp(Interpolations.LINEAR);
    }

    private static void item(KeyframeChannel<ItemStack> channel, float tick, ItemStack stack)
    {
        int key = channel.insert(tick, stack == null ? ItemStack.EMPTY : stack.copy());
        channel.get(key).getInterpolation().setInterp(Interpolations.CONST);
    }

    public static ItemStack cacheItem(IEntity entity, boolean offhand, ItemStack fallback)
    {
        var view = PlayerActionState.view(entity, TrackerClientClip.currentTickDelta);
        if (view == null) return fallback;
        var channel = offhand ? view.clip().hands.offItem : view.clip().hands.mainItem;
        return channel.interpolate(view.clip().sourceTick(view.tick()), fallback).copy();
    }

    public static void apply(PlayerRenderState state)
    {
        IEntity entity = TrackerClientClip.currentEntity;
        if (entity == null) return;
        if (state.avatarRenderState != null) PlayerAppearance.apply(state.avatarRenderState, entity, TrackerClientClip.currentTickDelta);
        var hands = state.firstPersonHandsAndItems;
        hands.viewXRot = entity.getPitch();
        hands.viewYRot = entity.getHeadYaw();
        hands.xBob = hands.viewXRot;
        hands.yBob = hands.viewYRot;
        var view = PlayerActionState.view(entity, TrackerClientClip.currentTickDelta);
        if (view == null) return;
        var data = view.clip().hands;
        float time = view.clip().sourceTick(view.tick());
        hands.xBob -= data.pitchLag.interpolate(time, 0D).floatValue();
        hands.yBob -= data.yawLag.interpolate(time, 0D).floatValue();
        hands.mainHandHeight = data.main.interpolate(time, (double) hands.mainHandHeight).floatValue();
        hands.oldMainHandHeight = data.oldMain.interpolate(time, (double) hands.oldMainHandHeight).floatValue();
        hands.offHandHeight = data.off.interpolate(time, (double) hands.offHandHeight).floatValue();
        hands.oldOffHandHeight = data.oldOff.interpolate(time, (double) hands.oldOffHandHeight).floatValue();
    }
}
