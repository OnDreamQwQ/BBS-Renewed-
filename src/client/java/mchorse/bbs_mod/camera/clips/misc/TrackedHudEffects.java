package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.film.replays.ReplayHudEffects;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

import java.util.HashMap;
import java.util.Map;

/** Change only render-visible data, without ticking effects or applying gameplay callbacks. */
final class TrackedHudEffects implements AutoCloseable
{
    private final LocalPlayer player;
    private final Map<Holder<MobEffect>, MobEffectInstance> effects;
    private final int frozen;
    private final float saturation;
    private final int cooldown;
    private boolean closed;

    TrackedHudEffects(LocalPlayer player, IEntity entity)
    {
        this.player = player;
        this.effects = new HashMap<>(player.getActiveEffectsMap());
        this.frozen = player.getTicksFrozen();
        this.saturation = player.getFoodData().getSaturationLevel();
        this.cooldown = player.damageCooldownTime;
        try
        {
            player.getActiveEffectsMap().clear();
            this.effect(entity, "hud_poison", MobEffects.POISON);
            this.effect(entity, "hud_wither", MobEffects.WITHER);
            this.effect(entity, "hud_regeneration", MobEffects.REGENERATION);
            this.effect(entity, "hud_hunger", MobEffects.HUNGER);
            player.setTicksFrozen(Math.max(0, (int) ReplayHudEffects.get(entity, "frozen_ticks", 0D)));
            player.getFoodData().setSaturation(Math.max(0F, (float) ReplayHudEffects.get(entity, "food_saturation", 0D)));
            player.damageCooldownTime = Math.max(0, (int) ReplayHudEffects.get(entity, "damage_cooldown", 0D));
        }
        catch (Throwable error)
        {
            this.close();
            throw error;
        }
    }

    private void effect(IEntity entity, String id, Holder<MobEffect> effect)
    {
        if (ReplayHudEffects.get(entity, id, 0D) >= .5D)
            this.player.getActiveEffectsMap().put(effect, new MobEffectInstance(effect, 2, 0, false, false, false));
    }

    @Override
    public void close()
    {
        if (this.closed) return;
        this.player.getActiveEffectsMap().clear();
        this.player.getActiveEffectsMap().putAll(this.effects);
        this.player.setTicksFrozen(this.frozen);
        this.player.getFoodData().setSaturation(this.saturation);
        this.player.damageCooldownTime = this.cooldown;
        this.closed = true;
    }
}
