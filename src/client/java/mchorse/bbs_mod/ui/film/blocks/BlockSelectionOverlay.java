package mchorse.bbs_mod.ui.film.blocks;

import mchorse.bbs_mod.camera.Camera;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.utils.Area;
import net.minecraft.core.BlockPos;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Uses the UI batcher's Vulkan pipeline; the layer is absent from film exports. */
final class BlockSelectionOverlay
{
    private BlockSelectionOverlay() {}

    static void draw(UIContext context, UIFilmPanel panel, BlockSelection selection, BlockPos first, BlockPos last)
    {
        Area area = panel.preview.getViewport();
        Camera camera = panel.getCamera();
        Matrix4f matrix = new Matrix4f(camera.projection).mul(camera.view);
        context.batcher.clip(area, context);
        for (BlockPos pos : selection.blocks().keySet())
            box(context, area, camera, matrix, pos, pos.offset(1, 1, 1), 0xC040DAFF);
        if (first != null && last != null)
            box(context, area, camera, matrix,
                new BlockPos(Math.min(first.getX(), last.getX()), Math.min(first.getY(), last.getY()), Math.min(first.getZ(), last.getZ())),
                new BlockPos(Math.max(first.getX(), last.getX()) + 1, Math.max(first.getY(), last.getY()) + 1, Math.max(first.getZ(), last.getZ()) + 1), 0xFFFFCF60);
        context.batcher.unclip(context);
    }

    private static void box(UIContext context, Area area, Camera camera, Matrix4f matrix, BlockPos min, BlockPos max, int color)
    {
        float x1 = Float.POSITIVE_INFINITY, y1 = Float.POSITIVE_INFINITY, x2 = Float.NEGATIVE_INFINITY, y2 = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < 8; i++)
        {
            Vector4f point = new Vector4f((float) (((i & 1) == 0 ? min.getX() : max.getX()) - camera.position.x),
                (float) (((i & 2) == 0 ? min.getY() : max.getY()) - camera.position.y),
                (float) (((i & 4) == 0 ? min.getZ() : max.getZ()) - camera.position.z), 1F).mul(matrix);
            if (point.w <= 0.001F) return;
            float x = area.x + (point.x / point.w + 1F) * 0.5F * area.w;
            float y = area.y + (1F - point.y / point.w) * 0.5F * area.h;
            x1 = Math.min(x1, x); x2 = Math.max(x2, x); y1 = Math.min(y1, y); y2 = Math.max(y2, y);
        }
        context.batcher.outline(x1, y1, x2, y2, color);
    }
}
