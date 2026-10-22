package mchorse.bbs_mod.film.replays;

import mchorse.bbs_mod.forms.entities.EntityState;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.MCEntity;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Recorded body states (BBS FS e383f1930) and HUD values. Tick-local counters are saved,
 * rather than reconstructed from playback history, so reverse seeking stays deterministic.
 */
public final class ReplayZustaende
{
    static final String[] IDS = {EntityState.SWIMMING, EntityState.FLYING, EntityState.GLIDING, EntityState.LEANING, EntityState.ROLL};
    public static final String ARMOR = "armor", XP_LEVEL = "xp_level", XP_PROGRESS = "xp_progress", XP_AGE = "xp_display_age";
    private static Map<IEntity, HudSample> hudSamples;

    public record HudSample(int armor, int experienceLevel, float experienceProgress, int experienceDisplayAge) {}

    private static synchronized Map<IEntity, HudSample> hudSamples()
    {
        /* A live swap does not run static initializers. */
        if (hudSamples == null)
        {
            hudSamples = Collections.synchronizedMap(new WeakHashMap<>());
        }

        return hudSamples;
    }

    private static List<String> hudIds()
    {
        return List.of(ARMOR, XP_LEVEL, XP_PROGRESS, XP_AGE);
    }

    private static void hudChannels(ReplayKeyframes keyframes)
    {
        ReplayHudVitals.channels(keyframes);
        ReplayHudEffects.channels(keyframes);
        for (String id : hudIds())
        {
            if (keyframes.get(id) == null)
            {
                keyframes.add(new KeyframeChannel<>(id, KeyframeFactories.DOUBLE));
            }
        }
    }

    public static List<String> curatedChannels(ReplayKeyframes keyframes)
    {
        hudChannels(keyframes);
        List<String> ids = new ArrayList<>(ReplayKeyframes.CURATED_CHANNELS);
        ids.addAll(hudIds());
        ids.addAll(ReplayHudVitals.ids());
        ids.addAll(ReplayHudEffects.ids());

        return ids;
    }

    /** Old films still have equipment tracks; evaluate their vanilla armor modifiers. */
    public static HudSample hud(IEntity entity)
    {
        HudSample sample = hudSamples().get(entity);

        if (sample != null && sample.armor() >= 0)
        {
            return sample;
        }

        AttributeInstance armor = new AttributeInstance(Attributes.ARMOR, value -> {});

        for (EquipmentSlot slot : List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET))
        {
            entity.getEquipmentStack(slot).forEachModifier(slot, (attribute, modifier) ->
            {
                if (attribute.equals(Attributes.ARMOR))
                {
                    armor.addOrUpdateTransientModifier(modifier);
                }
            });
        }

        return sample == null ? new HudSample((int) armor.getValue(), -1, 0F, 100)
            : new HudSample((int) armor.getValue(), sample.experienceLevel(), sample.experienceProgress(), sample.experienceDisplayAge());
    }

    private static double hudValue(ReplayKeyframes keyframes, String id, float tick, double fallback)
    {
        KeyframeChannel<Double> channel = kanal(keyframes, id);

        return channel == null ? fallback : channel.interpolate((float) Math.floor(tick), fallback);
    }

    private static void hudInsert(ReplayKeyframes keyframes, String id, int tick, double value)
    {
        KeyframeChannel<Double> channel = kanal(keyframes, id);
        int index = channel.insert(tick, value);
        channel.get(index).getInterpolation().setInterp(Interpolations.CONST);
    }

    public static void recordExperienceDisplayAge(ReplayKeyframes keyframes, int tick, int age)
    {
        hudChannels(keyframes);
        hudInsert(keyframes, XP_AGE, tick, Math.max(0, Math.min(100, age)));
    }

    private ReplayZustaende()
    {}

    static void anlegen(ReplayKeyframes keyframes)
    {
        for (String id : IDS) keyframes.add(new KeyframeChannel<>(id, KeyframeFactories.DOUBLE));
        hudChannels(keyframes);
    }

    @SuppressWarnings("unchecked")
    private static KeyframeChannel<Double> kanal(ReplayKeyframes keyframes, String id)
    {
        return (KeyframeChannel<Double>) keyframes.get(id);
    }

    static void aufnehmen(ReplayKeyframes keyframes, IEntity entity, int tick, boolean complete)
    {
        kanal(keyframes, EntityState.SWIMMING).insert(tick, entity.isSwimming() ? 1D : 0D);
        kanal(keyframes, EntityState.FLYING).insert(tick, entity.isFlying() ? 1D : 0D);
        kanal(keyframes, EntityState.GLIDING).insert(tick, entity.isFallFlying() ? 1D : 0D);
        kanal(keyframes, EntityState.LEANING).insert(tick, (double) entity.getLeaningPitch(1F));
        kanal(keyframes, EntityState.ROLL).insert(tick, (double) entity.getRoll());

        if (complete)
        {
            ReplayHudVitals.record(keyframes, entity, tick);
            ReplayHudEffects.record(keyframes, entity, tick);
            hudChannels(keyframes);
            HudSample sample = hud(entity);

            if (entity instanceof MCEntity wrapper && wrapper.getMcEntity() instanceof LivingEntity living)
            {
                Player player = living instanceof Player value ? value : null;
                sample = new HudSample(living.getArmorValue(), player == null ? -1 : player.experienceLevel,
                    player == null ? 0F : player.experienceProgress, 100);
            }

            hudInsert(keyframes, ARMOR, tick, sample.armor());

            if (sample.experienceLevel() >= 0)
            {
                hudInsert(keyframes, XP_LEVEL, tick, sample.experienceLevel());
                hudInsert(keyframes, XP_PROGRESS, tick, sample.experienceProgress());
            }
        }
    }

    static void einfuegenInterpoliert(ReplayKeyframes keyframes, int tick)
    {
        ReplayHudVitals.insertInterpolated(keyframes, tick);
        ReplayHudEffects.insertInterpolated(keyframes, tick);
        for (String id : IDS) kanal(keyframes, id).insertInterpolated(tick);
        for (String id : hudIds())
        {
            KeyframeChannel<Double> channel = kanal(keyframes, id);

            if (channel != null && !channel.isEmpty())
            {
                hudInsert(keyframes, id, tick, hudValue(keyframes, id, tick, 0D));
            }
        }
    }

    static boolean an(ReplayKeyframes keyframes, String id, float tick)
    {
        return EntityState.isOn(kanal(keyframes, id).interpolate(tick));
    }

    static int roll(ReplayKeyframes keyframes, float tick)
    {
        return kanal(keyframes, EntityState.ROLL).interpolate(tick).intValue();
    }

    /** A mounted or sitting body neither swims nor flies. */
    static void anwenden(ReplayKeyframes keyframes, IEntity entity, float tick, boolean gesetzt)
    {
        ReplayHudVitals.apply(keyframes, entity, tick);
        ReplayHudEffects.apply(keyframes, entity, tick);
        if (keyframes.getParent() instanceof Replay replay)
            mchorse.bbs_mod.actions.types.PlayerActionState.bind(replay, tick, entity);
        entity.setSwimming(!gesetzt && an(keyframes, EntityState.SWIMMING, tick));
        entity.setFlying(!gesetzt && an(keyframes, EntityState.FLYING, tick));
        entity.setFallFlying(!gesetzt && an(keyframes, EntityState.GLIDING, tick));
        entity.setLeaningPitch(gesetzt ? 0F : kanal(keyframes, EntityState.LEANING).interpolate(tick).floatValue());
        entity.setRoll(roll(keyframes, tick));
        double armor = hudValue(keyframes, ARMOR, tick, -1D);
        double level = hudValue(keyframes, XP_LEVEL, tick, -1D);

        if (armor < 0D && level < 0D)
        {
            hudSamples().remove(entity);
        }
        else
        {
            hudSamples().put(entity, new HudSample((int) armor, (int) level,
                (float) hudValue(keyframes, XP_PROGRESS, tick, 0D), (int) hudValue(keyframes, XP_AGE, tick, 100D)));
        }
    }

    /**
     * A real entity played from a replay (an actor, the first person player): the crouch, the
     * swim, the glide flag (what spreads the wings on every client), the pose they add up to and
     * the glide's roll. Creative flight is a permission on a real player and is not written.
     */
    public static void aufFigur(ReplayKeyframes keyframes, net.minecraft.world.entity.LivingEntity entity, float tick, boolean sneaking)
    {
        boolean swimming = an(keyframes, EntityState.SWIMMING, tick), gliding = an(keyframes, EntityState.GLIDING, tick);

        entity.setShiftKeyDown(sneaking);
        entity.setSwimming(swimming);
        ((mchorse.bbs_mod.mixin.EntityFlagInvoker) entity).bbs$setSharedFlag(EntityState.FALL_FLYING_FLAG, gliding);
        entity.setPose(EntityState.pose(gliding, swimming, sneaking));
        ((mchorse.bbs_mod.mixin.LivingEntityFallFlyAccessor) entity).bbs$setFallFlyTicks(roll(keyframes, tick));
        if (keyframes.getParent() instanceof Replay replay)
            mchorse.bbs_mod.actions.types.PlayerActionState.applyRecordedPose(replay, entity, tick);
    }

    /** Lean and roll onto an unticked vanilla body (a mob form's), which never grows them itself. */
    public static void koerper(net.minecraft.world.entity.LivingEntity body, float lean, int roll)
    {
        var zugang = (mchorse.bbs_mod.mixin.LivingEntityFallFlyAccessor) body;

        zugang.bbs$setSwimAmount(lean);
        zugang.bbs$setSwimAmountO(lean);
        zugang.bbs$setFallFlyTicks(roll);
    }
}
