package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DebugScreenOverlay.class)
public abstract class RecordedDebugHudMixin
{
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void bbs$beforeDebug(GuiGraphicsExtractor graphics, CallbackInfo ci)
    {
        MixinBruecke.rufe("HudAufnahmeLogik", "anfang", "debug", graphics);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void bbs$afterDebug(GuiGraphicsExtractor graphics, CallbackInfo ci)
    {
        MixinBruecke.rufe("HudAufnahmeLogik", "ende", "debug", graphics);
    }
}
