package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Native status-bar inputs; icon/text overlays remain independent action clips. */
public final class ReplayHudEffects
{
    private static Map<IEntity, Map<String, Double>> frames;

    private ReplayHudEffects() {}

    public static List<String> ids()
    {
        return List.of("hud_poison", "hud_wither", "hud_regeneration", "hud_hunger",
            "frozen_ticks", "food_saturation", "damage_cooldown", "hardcore_hearts");
    }

    private static synchronized Map<IEntity, Map<String, Double>> frames()
    {
        if (frames == null) frames = Collections.synchronizedMap(new WeakHashMap<>());
        return frames;
    }

    public static double get(IEntity entity, String id, double fallback)
    {
        Map<String, Double> frame = frames().get(entity);
        return frame == null ? fallback : frame.getOrDefault(id, fallback);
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
        Map<String, Double> values = new LinkedHashMap<>();
        for (String id : ids()) values.put(id, get(entity, id, 0D));
        if (entity instanceof MCEntity wrapper && wrapper.getMcEntity() instanceof LivingEntity living)
        {
            values.put("hud_poison", living.hasEffect(MobEffects.POISON) ? 1D : 0D);
            values.put("hud_wither", living.hasEffect(MobEffects.WITHER) ? 1D : 0D);
            values.put("hud_regeneration", living.hasEffect(MobEffects.REGENERATION) ? 1D : 0D);
            values.put("hud_hunger", living.hasEffect(MobEffects.HUNGER) ? 1D : 0D);
            values.put("frozen_ticks", (double) living.getTicksFrozen());
            values.put("food_saturation", living instanceof Player player ? (double) player.getFoodData().getSaturationLevel() : 0D);
            values.put("damage_cooldown", (double) living.damageCooldownTime);
            values.put("hardcore_hearts", living.level().getLevelData().isHardcore() ? 1D : 0D);
        }
        values.forEach((id, value) -> insert(keys, id, tick, value));
    }

    static void insertInterpolated(ReplayKeyframes keys, int tick)
    {
        for (String id : ids())
        {
            KeyframeChannel<Double> channel = channel(keys, id);
            if (channel != null && !channel.isEmpty()) insert(keys, id, tick, channel.interpolate((float) Math.floor(tick)));
        }
    }

    static void apply(ReplayKeyframes keys, IEntity entity, float tick)
    {
        Map<String, Double> values = new LinkedHashMap<>();
        for (String id : ids())
        {
            KeyframeChannel<Double> channel = channel(keys, id);
            if (channel != null && !channel.isEmpty()) values.put(id, channel.interpolate((float) Math.floor(tick), 0D));
        }
        frames().put(entity, Map.copyOf(values));
    }
}
