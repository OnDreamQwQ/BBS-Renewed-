package mchorse.bbs_mod.forms.renderers.utils;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import mchorse.bbs_mod.client.FormPipelines;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.renderers.FormRenderingContext;
import mchorse.bbs_mod.graphics.Blockmodell;
import mchorse.bbs_mod.graphics.PickZiel;
import mchorse.bbs_mod.graphics.SofortZeichner;

import java.util.ArrayList;
import java.util.List;

/** Block model faces written directly to the ID target, like LabelPickQuad. */
public final class BlockPickMesh
{
    private static ByteBufferBuilder memory;

    private BlockPickMesh() {}

    public static void draw(BlockForm form, FormRenderingContext context)
    {
        if (form.color.get().a * ((context.color >>> 24) / 255F) < 0.1F || Blockmodell.ebeneFuer(form.blockState.get()) == null) return;
        Positions positions = new Positions();
        context.stack.pushPose();
        try
        {
            context.stack.translate(-0.5F, 0F, -0.5F);
            if (!Blockmodell.viereckeAusZustand(context.stack.last(), positions, 0, context.overlay)) return;
        }
        finally { context.stack.popPose(); }
        if (positions.vertices.isEmpty()) return;
        if (memory == null) memory = new ByteBufferBuilder(4096);
        var vertices = SofortZeichner.beginnen(memory, PrimitiveTopology.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int id = context.getPickingIndex();
        int color = 0xFF000000 | ((id & 255) << 16) | (id & 0xFF00) | ((id >>> 16) & 255);
        for (int i = 0; i + 3 < positions.vertices.size(); i += 4)
            for (int corner : new int[] {0, 1, 2, 0, 2, 3})
            {
                float[] point = positions.vertices.get(i + corner);
                vertices.addVertex(point[0], point[1], point[2]).setColor(color);
            }
        SofortZeichner.zeichnen(FormPipelines.holen(PrimitiveTopology.TRIANGLES, false, true, false),
            vertices.buildOrThrow(), RenderSystem.getModelViewMatrixCopy(), null, null,
            PickZiel.pflicht(), PickZiel.tiefe());
    }

    private static final class Positions implements VertexConsumer
    {
        final List<float[]> vertices = new ArrayList<>();
        @Override public VertexConsumer addVertex(float x, float y, float z) { this.vertices.add(new float[] {x, y, z}); return this; }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setColor(int color) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setUv3(float u, float v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
        @Override public VertexConsumer setLineWidth(float width) { return this; }
    }
}
