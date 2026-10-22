package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.mixin.client.GuiGraphicsExtractorAccessor;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;

/** Containers extract their panel and player portrait in the background stratum too. */
final class GuiScreenBoundary implements ScreenEvents.BeforeExtract
{
    @Override
    public void beforeExtract(Screen screen, GuiGraphicsExtractor graphics, int x, int y, float delta)
    {
        GuiScreenState.firstForeground = GuiScreenState.size(((GuiGraphicsExtractorAccessor) graphics).bbs$getGuiRenderState());
        GuiScreenState.firstBackground = GuiScreenState.lastBackground = -1;
        graphics.nextStratum();
    }
}
