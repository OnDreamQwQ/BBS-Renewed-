package mchorse.bbs_mod.ui.film.selection;

import mchorse.bbs_mod.graphics.GpuReadback;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;
import java.util.LinkedHashSet;
import java.util.Set;

/** One exact ID-buffer transfer on release, using the same coordinates as single picking. */
final class StencilRectangle
{
    private StencilRectangle() {}

    static Set<Integer> read(StencilFormFramebuffer stencil, Area viewport, int ax, int ay, int bx, int by)
    {
        Set<Integer> ids = new LinkedHashSet<>();
        if (viewport.w <= 0 || viewport.h <= 0) return ids;
        int width = stencil.getFramebuffer().getMainTexture().width;
        int height = stencil.getFramebuffer().getMainTexture().height;
        double sx = width / (double) viewport.w;
        double sy = height / (double) viewport.h;
        int left = Math.max(0, (int) Math.floor((Math.min(ax, bx) - viewport.x) * sx));
        int right = Math.min(width, (int) Math.ceil((Math.max(ax, bx) - viewport.x) * sx));
        int bottom = Math.max(0, (int) Math.floor((viewport.ey() - Math.max(ay, by)) * sy));
        int top = Math.min(height, (int) Math.ceil((viewport.ey() - Math.min(ay, by)) * sy));
        if (right <= left || top <= bottom) return ids;
        ByteBuffer pixels = GpuReadback.readRgba8(stencil.getFramebuffer().getMainTexture().gpu(),
            new GpuReadback.Region(left, bottom, right - left, top - bottom), GpuReadback.Origin.NATIVE);
        try
        {
            for (int i = 0; i < pixels.limit(); i += 4)
            {
                if ((pixels.get(i + 3) & 255) == 0) continue;
                int id = (pixels.get(i) & 255) | (pixels.get(i + 1) & 255) << 8 | (pixels.get(i + 2) & 255) << 16;
                if (id > Gizmo.STENCIL_MAX) ids.add(id);
            }
        }
        finally { MemoryUtil.memFree(pixels); }
        return ids;
    }
}
