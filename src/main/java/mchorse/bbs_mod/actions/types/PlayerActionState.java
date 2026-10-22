package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.world.entity.Pose;
import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/** A weak association, not playback history: moving or deleting a clip takes effect on every read. */
public final class PlayerActionState
{
    public record Frame(WeakReference<Replay> replay, float tick) {}
    public record View(PlayerViewClip clip, float tick) {}
    public record Swing(float progress, net.minecraft.world.entity.LivingEntity.SwingDescription description) {}
    private static Map<Object, Frame> frames;
    private static synchronized Map<Object, Frame> frames()
    {
        if (frames == null) frames = Collections.synchronizedMap(new WeakHashMap<>());
        return frames;
    }

    private PlayerActionState() {}

    public static void apply(Replay replay, int tick, IEntity entity)
    {
        apply(replay, (float) tick, entity, null);
    }

    public static void apply(Replay replay, float tick, IEntity entity) { apply(replay, tick, entity, null); }

    public static void apply(Replay replay, float tick, IEntity entity, java.util.List<String> groups)
    {
        replay.keyframes.apply(tick, entity, groups);
        bind(replay, tick, entity);
    }

    public static void bind(Replay replay, float tick, IEntity entity)
    {
        Frame frame = new Frame(new WeakReference<>(replay), (float) Math.floor(tick));
        frames().put(entity, frame);
        if (entity instanceof mchorse.bbs_mod.forms.entities.MCEntity wrapper
            && !(wrapper.getMcEntity() instanceof net.minecraft.world.entity.player.Player)) frames().put(wrapper.getMcEntity(), frame);
    }

    public static Frame frame(IEntity entity)
    {
        Frame frame = frames().get(entity);
        return frame == null && entity instanceof mchorse.bbs_mod.forms.entities.MCEntity wrapper
            && !(wrapper.getMcEntity() instanceof net.minecraft.world.entity.player.Player) ? frames().get(wrapper.getMcEntity()) : frame;
    }

    public static void applyClientActions(Replay replay, int tick, IEntity entity, mchorse.bbs_mod.film.Film film)
    {
        bind(replay, tick, entity);
        replay.applyClientActions(tick, entity, film);
    }

    public static void actorPose(Replay replay, net.minecraft.world.entity.LivingEntity actor, float tick, boolean sneaking)
    {
        mchorse.bbs_mod.film.replays.ReplayZustaende.aufFigur(replay.keyframes, actor, tick, sneaking);
    }

    public static void applyRecordedPose(Replay replay, net.minecraft.world.entity.LivingEntity actor, float tick)
    {
        var view = view(replay, tick);
        if (view != null && !view.clip().pose.get().isEmpty()) actor.setPose(Pose.valueOf(view.clip().pose.get()));
        bind(replay, tick, new mchorse.bbs_mod.forms.entities.MCEntity(actor));
    }

    public static View view(IEntity entity, float delta)
    {
        Frame frame = frame(entity);
        Replay replay = frame == null ? null : frame.replay().get();
        if (replay == null) return null;
        return view(replay, frame.tick() + delta);
    }

    public static View view(Replay replay, float tick)
    {
        if (replay.looping.get() > 0) tick %= replay.looping.get();
        PlayerViewClip selected = null;
        for (var clip : replay.actions.get())
            if (clip instanceof PlayerViewClip view && view.enabled.get() && tick >= view.tick.get()
                && tick < view.tick.get() + view.duration.get()
                && (selected == null || view.layer.get() >= selected.layer.get())) selected = view;
        return selected == null ? null : new View(selected, tick);
    }

    public static Pose pose(IEntity entity, Pose fallback)
    {
        View view = view(entity, 0F);
        if (view == null || view.clip().pose.get().isEmpty()) return fallback;
        try { return Pose.valueOf(view.clip().pose.get()); }
        catch (IllegalArgumentException error) { throw new IllegalStateException("Unknown recorded player pose", error); }
    }

    public static boolean hand(IEntity entity, float delta, boolean fallback)
    {
        View view = view(entity, delta);
        return view == null ? fallback : view.clip().perspective.get().equals("FIRST_PERSON")
            && !view.clip().hideHud.get() && !view.clip().pose.get().equals("SLEEPING");
    }

    public static boolean hud(IEntity entity, float delta, boolean fallback)
    {
        View view = view(entity, delta);
        return view == null ? fallback : !view.clip().hideHud.get();
    }

    public static Swing swing(IEntity entity, float delta)
    {
        Frame frame = frame(entity);
        Replay replay = frame == null ? null : frame.replay().get();
        if (replay == null) return null;
        float tick = frame.tick() + delta;
        if (replay.looping.get() > 0) tick %= replay.looping.get();
        SwipeActionClip selected = null;
        for (var clip : replay.actions.get())
            if (clip instanceof SwipeActionClip swipe && swipe.recorded().recorded.get() && swipe.enabled.get()
                && tick >= swipe.tick.get() && tick < swipe.tick.get() + swipe.duration.get()
                && swipe.recorded().covers(tick - swipe.tick.get())
                && (selected == null || swipe.layer.get() >= selected.layer.get())) selected = swipe;
        return selected == null ? null : new Swing(selected.recorded().progress(tick - selected.tick.get()), selected.recorded().description());
    }

    public static float swingProgress(IEntity entity, float delta, float fallback)
    {
        Swing swing = swing(entity, delta);
        View view = view(entity, delta);
        return swing != null ? swing.progress() : view != null && view.clip().recordedSwings.get() ? 0F : fallback;
    }

    public static net.minecraft.world.entity.LivingEntity.SwingDescription swingDescription(IEntity entity, float delta,
        net.minecraft.world.entity.LivingEntity.SwingDescription fallback)
    {
        Swing swing = swing(entity, delta);
        if (swing != null) return swing.description();
        View view = view(entity, delta);
        return view != null && view.clip().recordedSwings.get() ? new net.minecraft.world.entity.LivingEntity.SwingDescription(
            net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT,
            net.minecraft.world.item.component.SwingAnimation.DEFAULT.duration()) : fallback;
    }
}
