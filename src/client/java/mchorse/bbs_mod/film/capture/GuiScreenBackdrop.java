package mchorse.bbs_mod.film.capture;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.renderpearl.api.GpuFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import java.util.List;

/** Full-screen dimming stays fixed when the captured inventory is moved or scaled. */
final class GuiScreenBackdrop
{
    private static GuiRenderState state = new GuiRenderState();
    private static GuiRenderer renderer;
    private static TextureTarget buffer;
    private static boolean drawing;
    static boolean blur;

    static void begin(GuiRenderState source)
    {
        state.reset();
        try
        {
            var field = GuiRenderState.class.getDeclaredField("firstStratumAfterBlur");
            field.setAccessible(true);
            blur = field.getInt(source) < GuiScreenState.size(source);
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot read menu blur state", error); }
    }

    static boolean take(Object value)
    {
        if (!(value instanceof GuiElementRenderState element)
            || !(value instanceof ColoredRectangleRenderState || value instanceof BlitRenderState)) return false;
        var bounds = element.bounds();
        var window = Minecraft.getInstance().getWindow();
        if (bounds == null || bounds.left() > 0 || bounds.top() > 0
            || bounds.right() < window.getGuiScaledWidth() || bounds.bottom() < window.getGuiScaledHeight()) return false;
        state.addGuiElement(element);
        return true;
    }

    static RenderTarget target() { return drawing ? buffer : null; }
    static com.mojang.renderpearl.api.textures.GpuTexture texture() { return buffer.getColorTexture(); }

    static void render(int width, int height)
    {
        if (buffer == null || buffer.width != width || buffer.height != height)
        {
            if (buffer != null) buffer.destroyBuffers();
            buffer = new TextureTarget("bbs-menu-backdrop", width, height, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        }
        GuiScreenState.clear(buffer, () -> "bbs-menu-backdrop-clear");
        if (renderer == null)
            renderer = new GuiRenderer(state, Minecraft.getInstance().gameRenderer.featureRenderDispatcher(), List.of());
        drawing = true;
        try { renderer.render(); }
        finally { drawing = false; renderer.endFrame(); }
    }
}
