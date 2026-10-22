package mchorse.bbs_mod.film.capture;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import java.util.List;

final class HudPassCapture
{
    private static TextureTarget buffer;
    private static GuiRenderState state;
    private static GuiRenderer renderer;
    private static boolean drawing;

    private HudPassCapture() {}

    static RenderTarget target() { return drawing ? buffer : null; }

    static GuiPassCapture.Frame render(GuiRenderState captured, String kind)
    {
        var mc = Minecraft.getInstance();
        var window = mc.gameRenderer.gameRenderState().windowRenderState;
        if (renderer == null)
        {
            state = new GuiRenderState();
            renderer = new GuiRenderer(state, mc.gameRenderer.featureRenderDispatcher(), List.of(
                new net.minecraft.client.gui.render.pip.GuiEntityRenderer(mc.getEntityRenderDispatcher()),
                new net.minecraft.client.gui.render.pip.GuiSkinRenderer(),
                new net.minecraft.client.gui.render.pip.GuiBookModelRenderer(),
                new net.minecraft.client.gui.render.pip.GuiBannerResultRenderer(mc.getAtlasManager()),
                new net.minecraft.client.gui.render.pip.GuiProfilerChartRenderer()));
        }
        if (buffer == null || buffer.width != window.width || buffer.height != window.height)
        {
            if (buffer != null) buffer.destroyBuffers();
            buffer = new TextureTarget("bbs-recorded-hud", window.width, window.height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        }
        GuiScreenState.clear(buffer, () -> "bbs-recorded-hud-clear");
        GuiScreenState.replace(state, captured);
        drawing = true;
        try { renderer.render(); }
        finally { drawing = false; renderer.endFrame(); }
        return new GuiPassCapture.Frame(buffer.getColorTexture(), buffer.width, buffer.height, kind, 0, 0, System.nanoTime(), null, false);
    }
}
