package mchorse.bbs_mod.film.capture;

import com.mojang.datafixers.util.Pair;
import mchorse.bbs_mod.actions.types.PlayerActionState;
import mchorse.bbs_mod.actions.types.PlayerViewClip;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.Horse;
import java.lang.reflect.Field;

/** Scope only the native HUD's inputs; no passenger events, world spawning or packets. */
public final class PlayerVehicleHud implements AutoCloseable
{
    private static Field vehicleField, jumpField, barField;
    private final LocalPlayer player;
    private final Entity vehicle;
    private final float jump;
    private final Object bar;
    private boolean closed;

    private static void fields()
    {
        if (vehicleField != null) return;
        try
        {
            Field vehicle = Entity.class.getDeclaredField("vehicle");
            Field jump = LocalPlayer.class.getDeclaredField("jumpRidingScale");
            Field bar = Hud.class.getDeclaredField("contextualInfoBar");
            vehicle.setAccessible(true); jump.setAccessible(true); bar.setAccessible(true);
            vehicleField = vehicle; jumpField = jump; barField = bar;
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Native vehicle HUD is unavailable", error); }
    }

    public static void record(PlayerViewClip clip, float time)
    {
        var player = Minecraft.getInstance().player;
        var living = player.getVehicle() instanceof LivingEntity value ? value : null;
        var jumping = player.jumpableVehicle();
        var data = clip.vehicleHud;
        sample(data.health, time, living == null ? 0D : living.getHealth());
        sample(data.maxHealth, time, living == null ? 0D : living.getMaxHealth());
        sample(data.showHealth, time, living != null && living.showVehicleHealth() ? 1D : 0D);
        sample(data.jumpable, time, jumping == null ? 0D : 1D);
        sample(data.jump, time, jumping == null ? 0D : player.getJumpRidingScale());
        sample(data.cooldown, time, jumping == null ? 0D : jumping.getJumpCooldown());
    }

    private static void sample(KeyframeChannel<Double> channel, float time, double value)
    {
        channel.get(channel.insert(time, value)).getInterpolation().setInterp(Interpolations.CONST);
    }

    public static PlayerVehicleHud open(IEntity entity)
    {
        var view = PlayerActionState.view(entity, 0F);
        return view == null || view.clip().vehicleHud.maxHealth.isEmpty() ? null : new PlayerVehicleHud(view);
    }

    private PlayerVehicleHud(PlayerActionState.View view)
    {
        fields();
        var mc = Minecraft.getInstance();
        this.player = mc.player;
        try
        {
            this.vehicle = (Entity) vehicleField.get(this.player);
            this.jump = jumpField.getFloat(this.player);
            this.bar = barField.get(mc.gui.hud);
        }
        catch (IllegalAccessException error) { throw new IllegalStateException("Cannot read vehicle HUD", error); }
        var data = view.clip().vehicleHud;
        float time = (float) Math.floor(view.clip().sourceTick(view.tick()));
        boolean health = data.showHealth.interpolate(time, 0D) >= .5D, jumping = data.jumpable.interpolate(time, 0D) >= .5D;
        HudMount mount = health || jumping ? new HudMount(this.player, health, jumping,
            Math.max(0, data.cooldown.interpolate(time, 0D).intValue())) : null;
        if (mount != null)
        {
            mount.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Math.max(1D, data.maxHealth.interpolate(time, 20D)));
            mount.setHealth(Math.clamp(data.health.interpolate(time, 0D).floatValue(), 0F, mount.getMaxHealth()));
        }
        try
        {
            vehicleField.set(this.player, mount);
            jumpField.setFloat(this.player, Math.clamp(data.jump.interpolate(time, 0D).floatValue(), 0F, 1F));
            // Vanilla's contextual bar caches the previous vehicle in its constructor.
            barField.set(mc.gui.hud, Pair.of(null, ((Pair<?, ?>) this.bar).getSecond()));
        }
        catch (IllegalAccessException error) { this.close(); throw new IllegalStateException("Cannot apply vehicle HUD", error); }
    }

    @Override public void close()
    {
        if (this.closed) return;
        try
        {
            vehicleField.set(this.player, this.vehicle);
            jumpField.setFloat(this.player, this.jump);
            barField.set(Minecraft.getInstance().gui.hud, this.bar);
            this.closed = true;
        }
        catch (IllegalAccessException error) { throw new IllegalStateException("Cannot restore vehicle HUD", error); }
    }

    private static final class HudMount extends Horse
    {
        private final LocalPlayer rider;
        private final boolean health, jumping;
        private final int cooldown;
        private HudMount(LocalPlayer player, boolean health, boolean jumping, int cooldown)
        {
            super(EntityTypes.HORSE, player.level());
            this.rider = player; this.health = health; this.jumping = jumping; this.cooldown = cooldown;
        }
        @Override public boolean showVehicleHealth() { return this.health; }
        @Override public boolean canJump() { return this.jumping; }
        @Override public int getJumpCooldown() { return this.cooldown; }
        @Override public LivingEntity getControllingPassenger() { return this.rider; }
    }
}
