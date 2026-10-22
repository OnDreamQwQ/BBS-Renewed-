package com.davincilink;

import mchorse.bbs_mod.ui.utils.Area;

/** One aspect-preserving rectangle for the Resolve texture, viewer, picking and test input. */
final class DavinciTabBounds
{
    private DavinciTabBounds() {}

    static Area fit(Area available, int width, int height)
    {
        if (width <= 0 || height <= 0 || available.w <= 0 || available.h <= 0) return available;
        double scale = Math.min(1D / mchorse.bbs_mod.BBSModClient.getGUIScale(),
            Math.min((double) available.w / width, (double) available.h / height));
        int w = Math.max(1, Math.min(available.w, (int) Math.round(width * scale)));
        int h = Math.max(1, Math.min(available.h, (int) Math.round(height * scale)));
        if (w == available.w && h == available.h) return available;
        return new Area(available.x + (available.w - w) / 2, available.y + (available.h - h) / 2, w, h);
    }
}
