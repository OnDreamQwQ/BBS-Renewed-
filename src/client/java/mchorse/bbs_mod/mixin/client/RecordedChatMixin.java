package mchorse.bbs_mod.mixin.client;

import com.afrobama.bbstools.client.blender.MixinBruecke;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public abstract class RecordedChatMixin
{
    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("HEAD"))
    private void bbs$beforeChat(GuiGraphicsExtractor graphics, Font font, int ticks, int x, int y, ChatComponent.DisplayMode mode, boolean cursor, CallbackInfo ci)
    {
        MixinBruecke.rufe("HudAufnahmeLogik", "anfang", "chat", graphics);
    }

    @Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/gui/Font;IIILnet/minecraft/client/gui/components/ChatComponent$DisplayMode;Z)V", at = @At("RETURN"))
    private void bbs$afterChat(GuiGraphicsExtractor graphics, Font font, int ticks, int x, int y, ChatComponent.DisplayMode mode, boolean cursor, CallbackInfo ci)
    {
        MixinBruecke.rufe("HudAufnahmeLogik", "ende", "chat", graphics);
    }
}
