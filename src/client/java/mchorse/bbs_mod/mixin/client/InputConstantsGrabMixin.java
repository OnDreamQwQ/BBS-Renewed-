package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Leased window: UIFilmController grabs through InputConstants directly, past MouseMixin; grabbed, GLFW stopped
 * reporting motion and the workplace's pointer stuck at 1919,1079 (probe, 2026-10-20). */
@Mixin(InputConstants.class)
public abstract class InputConstantsGrabMixin
{
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true, require = 1)
    private static void bbs$fensterGreifen(CallbackInfo ci)
    {
        if (MixinBruecke.rufeUndAbbrechen("FensterLeiheLogik", "greifen"))
        {
            ci.cancel();
        }
    }
}
