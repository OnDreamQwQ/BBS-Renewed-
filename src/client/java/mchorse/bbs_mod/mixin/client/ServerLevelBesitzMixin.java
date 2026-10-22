package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.material.Fluid;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Shared client: mobs and planned block/fluid ticks run in the context (layer) of the workplace that started them. */
@Mixin(ServerLevel.class)
public abstract class ServerLevelBesitzMixin
{
    @Inject(method = "addFreshEntity", at = @At("HEAD"))
    private void bbs$besitzMerken(Entity wesen, CallbackInfoReturnable<Boolean> info)
    {
        MixinBruecke.rufe("BesitzLogik", "merken", wesen);
    }

    @WrapMethod(method = "tickNonPassenger")
    private void bbs$wesenImBesitzer(Entity wesen, Operation<Void> original)
    {
        Object vorher = MixinBruecke.rufe("BesitzLogik", "betreten", wesen);

        try
        {
            original.call(wesen);
        }
        finally
        {
            MixinBruecke.rufe("BesitzLogik", "verlassen", vorher);
        }
    }

    @WrapMethod(method = "tickBlock")
    private void bbs$blockImBesitzer(BlockPos pos, Block block, Operation<Void> original)
    {
        Object vorher = MixinBruecke.rufe("BesitzLogik", "betreten", pos, block);

        try
        {
            original.call(pos, block);
        }
        finally
        {
            MixinBruecke.rufe("BesitzLogik", "verlassen", vorher);
        }
    }

    @WrapMethod(method = "tickFluid")
    private void bbs$fluidImBesitzer(BlockPos pos, Fluid fluid, Operation<Void> original)
    {
        Object vorher = MixinBruecke.rufe("BesitzLogik", "betreten", pos, fluid);

        try
        {
            original.call(pos, fluid);
        }
        finally
        {
            MixinBruecke.rufe("BesitzLogik", "verlassen", vorher);
        }
    }
}
