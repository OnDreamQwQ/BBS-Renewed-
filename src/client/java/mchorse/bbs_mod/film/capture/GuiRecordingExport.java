package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.camera.controller.CameraWorkCameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.client.ExportHud;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import java.util.List;

/** Menus belong to the exported film, while the live editor's controls belong to the window. */
public final class GuiRecordingExport
{
    private static GuiRenderState state;
    private static GuiRenderer renderer;
    private static boolean active;

    private GuiRecordingExport() {}

    public static boolean active() { return active; }

    public static void draw()
    {
        var mc = Minecraft.getInstance();
        var target = BBSRendering.getFramebuffer();
        var controller = BBSModClient.getCameraController().getCurrent();
        if (!BBSModClient.getVideoRecorder().isRecording() || !BBSRendering.canRender || target == null
            || !(controller instanceof CameraWorkCameraController work) || !GuiRecordingPlayback.hasMenu(work.getContext())) return;
        if (renderer == null)
        {
            state = new GuiRenderState();
            renderer = new GuiRenderer(state, mc.gameRenderer.featureRenderDispatcher(), List.of());
        }
        var window = mc.gameRenderer.gameRenderState().windowRenderState;
        int width = window.width, height = window.height, scale = window.guiScale;
        int guiScale = Math.max(1, scale);
        int guiWidth = (int) Math.ceil(target.width / (double) guiScale);
        int guiHeight = (int) Math.ceil(target.height / (double) guiScale);
        int[] saved = ExportHud.guiGroesse(new int[] {guiWidth, guiHeight, guiScale});
        window.width = target.width;
        window.height = target.height;
        window.guiScale = guiScale;
        active = true;
        state.reset();
        try
        {
            var graphics = new GuiGraphicsExtractor(mc, state, -1, -1);
            GuiRecordingPlayback.render(new Batcher2D(graphics), work.getContext(), new Area(0, 0, guiWidth, guiHeight));
            renderer.render();
        }
        finally
        {
            active = false;
            ExportHud.guiGroesse(saved);
            window.width = width;
            window.height = height;
            window.guiScale = scale;
            renderer.endFrame();
        }
    }
}
