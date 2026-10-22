package mchorse.bbs_mod.actions.types.blocks;

import mchorse.bbs_mod.actions.SuperFakePlayer;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.mc.ValueBlockState;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;

public class PlaceBlockActionClip extends BlockActionClip
{
    public final ValueBlockState state = new ValueBlockState("state");
    public final ValueBoolean drop = new ValueBoolean("drop", false);

    public PlaceBlockActionClip()
    {
        super();

        this.add(this.state);
        this.add(this.drop);
    }

    @Override
    public void applyAction(LivingEntity actor, SuperFakePlayer player, Film film, Replay replay, int tick)
    {
        BlockPos pos = new BlockPos(this.x.get(), this.y.get(), this.z.get());

        if (this.state.get().getBlock() == Blocks.AIR)
        {
            net.minecraft.world.level.block.state.BlockState previous = player.level().getBlockState(pos);
            if (!this.drop.get() && previous.getBlock() instanceof net.minecraft.world.level.block.AbstractBedBlock)
            {
                boolean creative = player.getAbilities().instabuild;
                try
                {
                    player.getAbilities().instabuild = true;
                    previous.getBlock().playerWillDestroy(player.level(), pos, previous, player);
                }
                finally { player.getAbilities().instabuild = creative; }
            }
            player.level().destroyBlock(pos, this.drop.get());
        }
        else
        {
            player.level().setBlockAndUpdate(pos, this.state.get());
            if (this.state.get().getBlock() instanceof net.minecraft.world.level.block.AbstractBedBlock bed
                && this.state.get().getValue(net.minecraft.world.level.block.AbstractBedBlock.PART)
                    == net.minecraft.world.level.block.state.properties.BedPart.FOOT)
                bed.setPlacedBy(player.level(), pos, this.state.get(), player, new net.minecraft.world.item.ItemStack(bed));
        }
    }

    @Override
    protected Clip create()
    {
        return new PlaceBlockActionClip();
    }
}
