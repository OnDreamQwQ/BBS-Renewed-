package mchorse.bbs_mod.cubic.render.vao;

import mchorse.bbs_mod.bobj.BOBJArmature;
import mchorse.bbs_mod.bobj.BOBJLoader;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.obj.shapes.ShapeKeys;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** CPU readback through the same morph and linear skinning used by the model draw. */
public final class PreviewBobjVertices
{
    private static final Map<BOBJLoader.CompiledData, BOBJLinearHaut> PALETTES = new WeakHashMap<>();

    private PreviewBobjVertices() {}

    public static List<float[]> capture(BOBJModel model, ShapeKeys keys)
    {
        BOBJArmature armature = model.getArmature();
        armature.setupMatrices();
        keys = keys == null ? new ShapeKeys() : keys.copy();
        List<float[]> meshes = new ArrayList<>();

        for (BOBJLoader.CompiledData mesh : model.getMeshes())
        {
            float[] source = mesh.posData;
            if (!mesh.shapeData.isEmpty() && !keys.shapeKeys.isEmpty())
            {
                try (Verzug morph = new Verzug(source, mesh.shapeData))
                {
                    if (morph.anwenden(keys.shapeKeys))
                    {
                        source = new float[source.length];
                        morph.daten().asFloatBuffer().get(source);
                    }
                }
            }
            float[] positions = source.clone();
            if (mesh.mesh.armature != null)
            {
                BOBJLinearHaut palette = PALETTES.computeIfAbsent(mesh, data -> BOBJLinearHaut.erstellen(
                    data.mesh.armature, data.posData, data.weightData, data.boneIndexData,
                    data.posData.length / 3));
                palette.aktualisieren(mesh.mesh.armature.matrices);
                float[] normals = new float[positions.length];
                for (int i = 0; i < positions.length / 3; i++) palette.vertex(source, mesh.normData, i, positions, normals);
            }
            meshes.add(positions);
        }
        return meshes;
    }
}
