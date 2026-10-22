package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** Native lifecycle boundaries distinguish cancelling a consumable from finishing it. */
public final class ItemUseRecording
{
    private ItemUseRecording() {}

    public static void decorate(UseItemActionClip clip, ServerPlayer player)
    {
        var data = clip.recorded();
        data.food.set(player.getFoodData().getFoodLevel());
        data.creative.set(player.getAbilities().instabuild);
        data.projectile.set(player.getProjectile(clip.itemStack.get()).copy());
    }

    public static void released(Object raw, Level world, LivingEntity user, int remaining)
    {
        record(raw, user, "release", remaining);
    }

    public static void finished(Object raw, Level world, LivingEntity user)
    {
        record(raw, user, "finish", 0);
    }

    private static void record(Object raw, LivingEntity user, String phase, int remaining)
    {
        if (!(user instanceof ServerPlayer player) || !(raw instanceof ItemStack stack)) return;
        BBSMod.getActions().addAction(player, () ->
        {
            var clip = new UseItemActionClip();
            clip.itemStack.set(stack.copy());
            clip.hand.set(player.getUsedItemHand() == InteractionHand.MAIN_HAND);
            var data = clip.recorded();
            data.phase.set(phase);
            data.ticks.set(Math.max(0, stack.getUseDuration(player) - remaining));
            decorate(clip, player);
            clip.title.set(phase.equals("finish") ? "Finish using item" : "Release item");
            return clip;
        });
    }
}
