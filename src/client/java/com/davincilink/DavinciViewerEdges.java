package com.davincilink;

/** Refines the sampled component's border without another full-resolution image scan. */
final class DavinciViewerEdges
{
    private DavinciViewerEdges() {}

    private static boolean key(byte[] pixels, int width, int x, int y)
    {
        int i = (y * width + x) * 4;
        /* Only border refinement accepts shaded key pixels. Initial component selection remains
         * the strict placeholder colour, so ordinary green footage is not a new candidate. */
        return (pixels[i + 1] & 255) - Math.max(pixels[i + 2] & 255, pixels[i] & 255) > DavinciChroma.TOLERANCE;
    }

    static int[] refine(byte[] pixels, int width, int height, int[] sampled, int step)
    {
        int x0 = sampled[0], y0 = sampled[1];
        int x1 = x0 + sampled[2] - step, y1 = y0 + sampled[3] - step;
        int left = x0, right = x1 + 1, top = y0, bottom = y1 + 1;
        int minX = Math.max(0, x0 - step + 1), minY = Math.max(0, y0 - step + 1);
        int maxX = Math.min(width, x1 + step * 2 - 1), maxY = Math.min(height, y1 + step * 2 - 1);
        for (int y = y0; y < Math.min(height, y0 + sampled[3]); y++)
        {
            if (key(pixels, width, x0, y))
            {
                int x = x0;
                while (x > minX && key(pixels, width, x - 1, y)) x--;
                left = Math.min(left, x);
            }
            if (key(pixels, width, x1, y))
            {
                int x = x1 + 1;
                while (x < maxX && key(pixels, width, x, y)) x++;
                right = Math.max(right, x);
            }
        }
        for (int x = left; x < right; x++)
        {
            if (key(pixels, width, x, y0))
            {
                int y = y0;
                while (y > minY && key(pixels, width, x, y - 1)) y--;
                top = Math.min(top, y);
            }
            if (key(pixels, width, x, y1))
            {
                int y = y1 + 1;
                while (y < maxY && key(pixels, width, x, y)) y++;
                bottom = Math.max(bottom, y);
            }
        }
        return new int[] {left, top, right - left, bottom - top};
    }
}
