package mchorse.bbs_mod.compat.lambdynlights;

import dev.lambdaurora.lambdynlights.api.behavior.DynamicLightBehavior;
import net.minecraft.core.BlockPos;

/** Immutable snapshots also keep chunk-light worker reads consistent during movement. */
final class ReplayItemLight implements DynamicLightBehavior
{
    private record Point(double x, double y, double z, int luminance, BoundingBox box) {}

    private volatile Point point;
    private Point previous;

    ReplayItemLight(double x, double y, double z, int luminance)
    {
        this.update(x, y, z, luminance);
    }

    void update(double x, double y, double z, int luminance)
    {
        Point old = this.point;
        if (old != null && old.x == x && old.y == y && old.z == z && old.luminance == luminance) return;
        int bx = (int) Math.floor(x);
        int by = (int) Math.floor(y);
        int bz = (int) Math.floor(z);
        this.point = new Point(x, y, z, luminance, new BoundingBox(bx, by, bz, bx + 1, by + 1, bz + 1));
    }

    @Override
    public double lightAtPos(BlockPos pos, double falloffRatio)
    {
        Point p = this.point;
        double x = pos.getX() + .5 - p.x;
        double y = pos.getY() + .5 - p.y;
        double z = pos.getZ() + .5 - p.z;
        return Math.max(0, p.luminance - Math.sqrt(x * x + y * y + z * z) * falloffRatio);
    }

    @Override
    public BoundingBox getBoundingBox()
    {
        return this.point.box;
    }

    @Override
    public boolean hasChanged()
    {
        Point current = this.point;
        boolean changed = current != this.previous;
        this.previous = current;
        return changed;
    }
}
