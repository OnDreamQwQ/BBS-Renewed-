package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import org.joml.Vector3f;
import java.util.List;

public final class PreviewBounds
{
    private final Vector3f min = new Vector3f(Float.POSITIVE_INFINITY);
    private final Vector3f max = new Vector3f(Float.NEGATIVE_INFINITY);
    private final Vector3f normal = new Vector3f();
    private float surfaceArea;

    public static PreviewBounds of(List<float[]> positions, List<float[]> reference)
    {
        PreviewBounds bounds = new PreviewBounds();
        boolean comparable = reference != null && positions.size() == reference.size();
        for (int m = 0; m < positions.size(); m++)
        {
            float[] mesh = positions.get(m);
            float[] before = comparable && reference.get(m).length == mesh.length ? reference.get(m) : null;
            for (int i = 0; i < mesh.length; i += 3)
            {
                if (before != null && Math.abs(mesh[i] - before[i]) + Math.abs(mesh[i + 1] - before[i + 1])
                    + Math.abs(mesh[i + 2] - before[i + 2]) <= 1e-5F) continue;
                bounds.add(mesh[i], mesh[i + 1], mesh[i + 2]);
            }
            if (before != null) bounds.surface(mesh, before);
        }
        return bounds;
    }

    public boolean valid()
    {
        return this.min.isFinite() && this.max.isFinite();
    }

    public Vector3f center()
    {
        return new Vector3f(this.min).add(this.max).mul(.5F);
    }

    public float diameter()
    {
        return this.min.distance(this.max);
    }

    public float unionDiameter(PreviewBounds other)
    {
        float x = Math.max(this.max.x, other.max.x) - Math.min(this.min.x, other.min.x);
        float y = Math.max(this.max.y, other.max.y) - Math.min(this.min.y, other.min.y);
        float z = Math.max(this.max.z, other.max.z) - Math.min(this.min.z, other.min.z);
        return (float) Math.sqrt(x * x + y * y + z * z);
    }

    public Vector3f viewDirection()
    {
        float x = Math.max(1e-6F, this.max.z - this.min.z);
        float z = Math.max(1e-6F, this.max.x - this.min.x);
        /* Look across the long axis instead of end-on into a lying player or a narrow limb. */
        float y = (float) (Math.hypot(x, z) * Math.tan(Math.PI / 8D));
        return new Vector3f(x, y, z).normalize();
    }

    public void include(PreviewBounds other)
    {
        this.min.min(other.min);
        this.max.max(other.max);
        this.normal.add(other.normal);
        this.surfaceArea += other.surfaceArea;
    }

    public Vector3f normal()
    {
        return this.normal.length() > this.surfaceArea * .1F ? new Vector3f(this.normal).normalize() : null;
    }

    private void surface(float[] positions, float[] reference)
    {
        Vector3f edge = new Vector3f(), other = new Vector3f();
        for (int i = 0; i + 8 < positions.length; i += 9)
        {
            boolean changed = false;
            for (int k = 0; k < 9; k++) changed |= Math.abs(positions[i + k] - reference[i + k]) > 1e-5F;
            if (!changed) continue;
            edge.set(positions[i + 3] - positions[i], positions[i + 4] - positions[i + 1], positions[i + 5] - positions[i + 2]);
            other.set(positions[i + 6] - positions[i], positions[i + 7] - positions[i + 1], positions[i + 8] - positions[i + 2]);
            edge.cross(other);
            this.normal.add(edge);
            this.surfaceArea += edge.length();
        }
    }

    public boolean overlaps(PreviewBounds other)
    {
        float margin = Math.min(this.diameter(), other.diameter()) * .2F;
        return this.min.x <= other.max.x + margin && this.max.x + margin >= other.min.x
            && this.min.y <= other.max.y + margin && this.max.y + margin >= other.min.y
            && this.min.z <= other.max.z + margin && this.max.z + margin >= other.min.z;
    }

    private void add(float x, float y, float z)
    {
        if (!Float.isFinite(x) || !Float.isFinite(y) || !Float.isFinite(z)) return;
        this.min.set(Math.min(this.min.x, x), Math.min(this.min.y, y), Math.min(this.min.z, z));
        this.max.set(Math.max(this.max.x, x), Math.max(this.max.y, y), Math.max(this.max.z, z));
    }
}
