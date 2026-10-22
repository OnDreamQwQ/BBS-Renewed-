package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(Hud.class)
public abstract class RecordedHeartVariantsMixin
{
    @ModifyArg(method = "extractHearts", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Hud;extractHeart(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Hud$HeartType;IIZZZ)V"), index = 4)
    private boolean bbs$recordedHardcore(boolean original)
    {
        return (Boolean) MixinBruecke.rufe("HudHeartVariantsLogik", "hardcore", original);
    }

    @ModifyExpressionValue(method = "extractPlayerHealth", at = @At(value = "INVOKE", target = "Lnet/minecraft/util/Util;getMillis()J"))
    private long bbs$recordedHealthMillis(long original)
    {
        return (Long) MixinBruecke.rufe("HudHeartVariantsLogik", "healthMillis", original);
    }
}
