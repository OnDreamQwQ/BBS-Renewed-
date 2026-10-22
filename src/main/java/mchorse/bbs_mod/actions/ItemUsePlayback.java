package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.items.GunItem;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodData;
import java.lang.reflect.Field;

/** Re-enact the native lifecycle without leaving inventory or ongoing use in the shared fake player. */
public final class ItemUsePlayback
{
    private static final Field FOOD = foodField();
    private record Shooter(LivingEntity actor, SuperFakePlayer fake) {}
    private static final ThreadLocal<Shooter> SHOOTER = new ThreadLocal<>();

    static
    {
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents.ENTITY_LOAD.register((entity, world) ->
        {
            var shooter = SHOOTER.get();
            if (shooter != null && shooter.actor() != null && entity instanceof net.minecraft.world.entity.projectile.Projectile projectile
                && projectile.getOwner() == shooter.fake()) projectile.setOwner(shooter.actor());
        });
    }
    private ItemUsePlayback() {}

    public static void apply(UseItemActionClip clip, LivingEntity actor, SuperFakePlayer player)
    {
        var data = clip.recorded();
        InteractionHand hand = clip.hand.get() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var originalHand = player.getItemInHand(hand);
        var originalAmmo = player.getInventory().getItem(9);
        var originalFood = player.getFoodData();
        boolean originalCreative = player.getAbilities().instabuild;
        var originalActor = GunItem.actor;
        Boolean actorCreative = actor instanceof Player target ? target.getAbilities().instabuild : null;
        var originalShooter = SHOOTER.get();
        try
        {
            var food = new FoodData();
            food.setFoodLevel(data.food.get());
            FOOD.set(player, food);
            player.getAbilities().instabuild = data.creative.get();
            player.getInventory().setItem(9, data.projectile.get().copy());
            var stack = clip.itemStack.get().copy();
            player.setItemInHand(hand, stack);
            GunItem.actor = actor;
            SHOOTER.set(new Shooter(actor, player));
            if (actor instanceof Player target) target.getAbilities().instabuild = data.creative.get();
            switch (data.phase.get())
            {
                case "use" -> stack.use(player.level(), player, hand);
                case "release" -> stack.releaseUsing(player.level(), player, Math.max(0, stack.getUseDuration(player) - data.ticks.get()));
                case "finish" -> stack.finishUsingItem(player.level(), actor == null ? player : actor);
                default -> throw new IllegalStateException("Unknown recorded item-use phase: " + data.phase.get());
            }
        }
        catch (IllegalAccessException error) { throw new IllegalStateException("Cannot prepare native item-use playback", error); }
        finally
        {
            player.stopUsingItem();
            player.setItemInHand(hand, originalHand);
            player.getInventory().setItem(9, originalAmmo);
            player.getAbilities().instabuild = originalCreative;
            if (actorCreative != null && actor instanceof Player target) target.getAbilities().instabuild = actorCreative;
            GunItem.actor = originalActor;
            if (originalShooter == null) SHOOTER.remove(); else SHOOTER.set(originalShooter);
            try { FOOD.set(player, originalFood); }
            catch (IllegalAccessException error) { throw new IllegalStateException("Cannot restore native item-use playback", error); }
        }
    }

    private static Field foodField()
    {
        try { var field = Player.class.getDeclaredField("foodData"); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Native food data changed", error); }
    }
}
