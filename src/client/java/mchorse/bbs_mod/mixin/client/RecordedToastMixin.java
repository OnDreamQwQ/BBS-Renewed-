package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.gui.components.toasts.ToastManager$ToastInstance")
public abstract class RecordedToastMixin
{
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void bbs$beforeToast(GuiGraphicsExtractor graphics, int width, CallbackInfo ci)
    {
        MixinBruecke.rufe("HudAufnahmeLogik", "toastAnfang", this, graphics);
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void bbs$afterToast(GuiGraphicsExtractor graphics, int width, CallbackInfo ci)
    {
        MixinBruecke.rufe("HudAufnahmeLogik", "toastEnde", this, graphics);
    }
}
