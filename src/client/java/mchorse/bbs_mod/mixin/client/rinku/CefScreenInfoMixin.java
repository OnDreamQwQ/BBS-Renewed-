package mchorse.bbs_mod.mixin.client.rinku;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Windows Rinku 3.0.5: avoid JCEF's double DeleteLocalRef in GetJNIScreenInfo. */
@Pseudo
@Mixin(targets = "org.cef.browser.CefBrowserOsr", remap = false)
public abstract class CefScreenInfoMixin
{
    @Inject(method = "getScreenInfo(Lorg/cef/browser/CefBrowser;Lorg/cef/handler/CefScreenInfo;)Z",
        at = @At("HEAD"), cancellable = true, remap = false)
    private void bbs$useCefScreenDefaults(CallbackInfoReturnable<Boolean> callback)
    {
        // CEF's supported default uses GetViewRect and a device scale factor of 1.
        // Returning true enters a native converter which deletes its caller's local ref.
        callback.setReturnValue(false);
    }
}
