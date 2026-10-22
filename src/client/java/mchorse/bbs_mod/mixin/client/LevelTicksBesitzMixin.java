package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;
import net.minecraft.world.ticks.LevelTicks;
import net.minecraft.world.ticks.ScheduledTick;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Shared client: remember which workplace planned a block/fluid tick (ServerLevelBesitzMixin runs it there). */
@Mixin(LevelTicks.class)
public abstract class LevelTicksBesitzMixin
{
    @Inject(method = "schedule", at = @At("HEAD"))
    private void bbs$planMerken(ScheduledTick<?> tick, CallbackInfo info)
    {
        MixinBruecke.rufe("BesitzLogik", "planen", tick);
    }
}
