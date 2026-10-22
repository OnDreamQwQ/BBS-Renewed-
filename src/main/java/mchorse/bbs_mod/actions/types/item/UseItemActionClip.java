package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

public class UseItemActionClip extends ItemActionClip
{
    public UseItemActionClip() { recorded(); }

    public RecordedItemUse recorded()
    {
        if (get("item_use") instanceof RecordedItemUse data) return data;
        var data = new RecordedItemUse();
        add(data);
        return data;
    }
    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        try
        {
            this.applyPositionRotation(player, replay, tick);
            mchorse.bbs_mod.actions.ItemUsePlayback.apply(this, actor, player);
        }
        finally
        {
            player.setItemInHand(InteractionHand.MAIN_HAND, main);
            player.setItemInHand(InteractionHand.OFF_HAND, off);
        }
    }

    @Override
    protected Clip create()
    {
        return new UseItemActionClip();
    }
}
