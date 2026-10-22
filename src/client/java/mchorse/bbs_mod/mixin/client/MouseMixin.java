package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;

import mchorse.bbs_mod.graphics.window.Window;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.input.MouseButtonInfo;

@Mixin(MouseHandler.class)
public class MouseMixin
{
    /* Window lease (ArbeitsplatzFenster): real device input goes to the leasing workplace, not mc.screen. */
    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    public void bbs$fensterTaste(long window, MouseButtonInfo info, int action, CallbackInfo ci)
    {
        if (MixinBruecke.rufeUndAbbrechen("FensterLeiheLogik", "maus", info, action))
        {
            ci.cancel();
        }
    }

    /* Leased window: vanilla grabs the mouse when the window has no screen (focus, setScreen(null)); grabbed, GLFW
     * reports relative motion and the workplace's pointer stuck at 1919,1079 (measured 2026-10-20 in the probe). */
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    public void bbs$fensterGreifen(CallbackInfo ci)
    {
        if (MixinBruecke.rufeUndAbbrechen("FensterLeiheLogik", "greifen"))
        {
            ci.cancel();
        }
    }

    @Inject(method = "onMove", at = @At("TAIL"))
    public void bbs$fensterBewegt(long window, double x, double y, double a, double b, CallbackInfo ci)
    {
        MixinBruecke.rufe("FensterLeiheLogik", "bewegt");
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    public void mouseScroll(long window, double horizontal, double vertical, CallbackInfo ci)
    {
        if (MixinBruecke.rufeUndAbbrechen("FensterLeiheLogik", "scrollen", horizontal, vertical))
        {
            ci.cancel();

            return;
        }

        MixinBruecke.rufe("EingabeDurchreichenLogik", "scrollen", window, vertical);
    }
}