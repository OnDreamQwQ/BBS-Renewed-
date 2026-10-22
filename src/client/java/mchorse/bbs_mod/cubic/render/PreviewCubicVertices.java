package mchorse.bbs_mod.cubic.render;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.PoseStack;
import it.unimi.dsi.fastutil.floats.FloatArrayList;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.data.model.ModelGroup;
import mchorse.bbs_mod.cubic.data.model.ModelVertex;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import org.joml.Vector3f;

/** Reuses the immediate renderer's posed cube and morph-key mesh traversal without drawing. */
public final class PreviewCubicVertices extends CubicCubeRenderer
{
    private final FloatArrayList positions = new FloatArrayList();

    private PreviewCubicVertices(ShapeKeys keys)
    {
        super(0, 0, null, keys);
    }

    public static float[] capture(Model model, ShapeKeys keys)
    {
        PreviewCubicVertices collector = new PreviewCubicVertices(keys);
        CubicRenderer.processRenderModel(collector, null, new PoseStack(), model);
        return collector.positions.toFloatArray();
    }

    @Override
    protected void writeVertex(BufferBuilder builder, PoseStack stack, ModelGroup group, ModelVertex vertex, Vector3f normal)
    {
        this.vertex.set(vertex.vertex.x, vertex.vertex.y, vertex.vertex.z, 1F);
        stack.last().pose().transform(this.vertex);
        this.positions.add(this.vertex.x);
        this.positions.add(this.vertex.y);
        this.positions.add(this.vertex.z);
    }
}
