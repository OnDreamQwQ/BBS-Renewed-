package mchorse.bbs_mod.film.capture;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.textures.GpuTexture;
import net.minecraft.client.Minecraft;
import java.util.function.Consumer;

/** A menu's actual rendered RGBA pass, before it is composited over the world. */
public final class GuiPassCapture
{
    public record Frame(GpuTexture texture, int width, int height, String screen,
                        double mouseX, double mouseY, long nanos,
                        GpuTexture backdrop, boolean blur) {}

    private static Consumer<Frame> sink;
    private static TextureTarget buffer;
    private static RenderTarget destination;
    private static String screen;
    private static Throwable failure;

    private GuiPassCapture() {}

    static boolean isCapturing() { return sink != null; }

    /** The texture is valid during the callback; enqueue its GPU readback there. */
    public static void setSink(Consumer<Frame> sink)
    {
        RenderSystem.assertOnRenderThread();
        if (destination != null)
        {
            throw new IllegalStateException("Cannot replace the GUI capture sink during its draw pass");
        }
        GuiPassCapture.sink = sink;
        if (sink != null) failure = null;
    }

    public static Throwable failure()
    {
        return failure;
    }

    public static RenderTarget target()
    {
        RenderTarget hud = HudPassCapture.target();
        if (hud != null) return hud;
        RenderTarget backdrop = GuiScreenBackdrop.target();
        if (backdrop != null) return backdrop;
        return GuiScreenState.drawing ? buffer : null;
    }

    /** A failed GUI renderer must never redirect the following world's draw into this buffer. */
    public static void beginFrame()
    {
        if (destination != null)
        {
            destination = null;
            sink = null;
            failure = new IllegalStateException("The recorded GUI pass did not finish");
            org.apache.logging.log4j.LogManager.getLogger("bbs/gui-recording").error(failure.getMessage(), failure);
            reportFailure(failure);
        }
        GuiScreenState.begin(sink != null);
    }

    public static void beforeGui()
    {
        Minecraft mc = Minecraft.getInstance();
        if (sink == null || mc.level == null || !GuiScreenState.ready() || !PlayerActionRecording.captureDue())
        {
            return;
        }
        if (destination != null)
        {
            throw new IllegalStateException("The recorded GUI pass is already open");
        }

        try
        {
        RenderTarget original = mc.gameRenderer.mainRenderTarget();
        var windowState = mc.gameRenderer.gameRenderState().windowRenderState;
        if (buffer == null || buffer.width != windowState.width || buffer.height != windowState.height)
        {
            if (buffer != null)
            {
                buffer.destroyBuffers();
            }
            buffer = new TextureTarget("bbs-recorded-gui", windowState.width, windowState.height,
                GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
        }
        GuiScreenState.clear(buffer, () -> "bbs-recorded-gui-clear");
        screen = mc.gui.screen().getClass().getName();
        destination = original;
        GuiScreenBackdrop.render(buffer.width, buffer.height);
        GuiScreenState.render();
        }
        catch (RuntimeException error)
        {
            destination = null;
            failure = error;
            reportFailure(error);
        }
    }

    public static void afterGui()
    {
        if (destination == null)
        {
            return;
        }

        destination = null;
        Minecraft mc = Minecraft.getInstance();
        try
        {
            Consumer<Frame> current = sink;
            if (current != null)
            {
                current.accept(new Frame(buffer.getColorTexture(), buffer.width, buffer.height,
                    screen, mc.mouseHandler.getScaledXPos(mc.getWindow()) / mc.getWindow().getGuiScaledWidth() * buffer.width,
                    mc.mouseHandler.getScaledYPos(mc.getWindow()) / mc.getWindow().getGuiScaledHeight() * buffer.height, System.nanoTime(),
                    GuiScreenBackdrop.texture(), GuiScreenBackdrop.blur));
            }
        }
        catch (RuntimeException error)
        {
            failure = error;
            sink = null;
            reportFailure(error);
        }
    }

    public static void close()
    {
        setSink(null);
        if (buffer != null)
        {
            buffer.destroyBuffers();
            buffer = null;
        }
    }

    private static void reportFailure(Throwable error)
    {
        sink = null;
        org.apache.logging.log4j.LogManager.getLogger("bbs/gui-recording").error("Menu capture failed", error);
        Minecraft.getInstance().gui.hud.setOverlayMessage(
            net.minecraft.network.chat.Component.literal("Menu capture failed: " + error.getMessage()), false);
    }

    static void fail(RuntimeException error)
    {
        failure = error;
        destination = null;
        reportFailure(error);
    }
}
