package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Native HUD inputs, evaluated at source ticks rather than the observer's current state. */
public final class ReplayHudVitals
{
    private static Map<IEntity, Sample> samples;

    public record Sample(float absorption, float maxHealth, int air, boolean submerged) {}

    private ReplayHudVitals() {}

    public static List<String> ids()
    {
        return List.of("absorption", "max_health", "air_supply", "submerged");
    }

    private static synchronized Map<IEntity, Sample> samples()
    {
        if (samples == null) samples = Collections.synchronizedMap(new WeakHashMap<>());
        return samples;
    }

    public static Sample get(IEntity entity)
    {
        return samples().getOrDefault(entity, new Sample(0F, 20F, 300, false));
    }

    static void channels(ReplayKeyframes keys)
    {
        for (String id : ids())
            if (keys.get(id) == null) keys.add(new KeyframeChannel<>(id, KeyframeFactories.DOUBLE));
    }

    @SuppressWarnings("unchecked")
    private static KeyframeChannel<Double> channel(ReplayKeyframes keys, String id)
    {
        return (KeyframeChannel<Double>) keys.get(id);
    }

    private static void insert(ReplayKeyframes keys, String id, int tick, double value)
    {
        KeyframeChannel<Double> channel = channel(keys, id);
        channel.get(channel.insert(tick, value)).getInterpolation().setInterp(Interpolations.CONST);
    }

    static void record(ReplayKeyframes keys, IEntity entity, int tick)
    {
        channels(keys);
        Sample sample = get(entity);
        if (entity instanceof MCEntity wrapper && wrapper.getMcEntity() instanceof LivingEntity living)
            sample = new Sample(living.getAbsorptionAmount(), living.getMaxHealth(), living.getAirSupply(),
                living.isEyeInFluid(FluidTags.WATER));
        insert(keys, "absorption", tick, sample.absorption());
        insert(keys, "max_health", tick, sample.maxHealth());
        insert(keys, "air_supply", tick, sample.air());
        insert(keys, "submerged", tick, sample.submerged() ? 1D : 0D);
    }

    static void insertInterpolated(ReplayKeyframes keys, int tick)
    {
        for (String id : ids())
        {
            KeyframeChannel<Double> channel = channel(keys, id);
            if (channel != null && !channel.isEmpty()) insert(keys, id, tick, channel.interpolate(tick));
        }
    }

    private static double value(ReplayKeyframes keys, String id, float tick, double fallback)
    {
        KeyframeChannel<Double> channel = channel(keys, id);
        return channel == null ? fallback : channel.interpolate((float) Math.floor(tick), fallback);
    }

    static void apply(ReplayKeyframes keys, IEntity entity, float tick)
    {
        samples().put(entity, new Sample((float) value(keys, "absorption", tick, 0D),
            (float) value(keys, "max_health", tick, 20D), (int) value(keys, "air_supply", tick, 300D),
            value(keys, "submerged", tick, 0D) >= .5D));
    }
}
