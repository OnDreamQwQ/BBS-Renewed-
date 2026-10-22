package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.cubic.constraints.ModelConstraintsRuntime;
import mchorse.bbs_mod.cubic.data.model.Model;
import mchorse.bbs_mod.cubic.model.bobj.BOBJModel;
import mchorse.bbs_mod.cubic.render.PreviewCubicVertices;
import mchorse.bbs_mod.cubic.render.vao.PreviewBobjVertices;
import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import net.minecraft.client.Minecraft;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import java.util.List;

/** Positions in the exact space following the thumbnail view matrix. */
public final class PreviewGeometry
{
    private PreviewGeometry() {}

    public static List<float[]> capture(ModelForm form)
    {
        ModelInstance instance = ModelFormRenderer.getModel(form);
        if (instance == null || Minecraft.getInstance().level == null) return List.of();
        ModelFormRenderer renderer = (ModelFormRenderer) FormUtilsClient.getRenderer(form);
        renderer.ensureAnimator(0F);
        StubEntity entity = new StubEntity(Minecraft.getInstance().level);
        entity.setForm(form);
        Matrix4f root = new Matrix4f(renderer.collectMatrices(entity, 0F).get("").matrix());
        instance.form = form;
        ModelConstraintsRuntime.apply(instance);
        float scale = form.uiScale.get() * instance.getUiScale();
        root.scale(scale);
        List<float[]> meshes;
        if (instance.getModel() instanceof BOBJModel bobj)
        {
            meshes = PreviewBobjVertices.capture(bobj, form.shapeKeys.get());
            /* ModelInstance.render adds this turn after the form and UI transforms. */
            root.rotateY((float) Math.PI);
        }
        else if (instance.getModel() instanceof Model cubic)
        {
            meshes = List.of(PreviewCubicVertices.capture(cubic, form.shapeKeys.get()));
        }
        else return List.of();
        Vector3f point = new Vector3f();
        for (float[] mesh : meshes)
        {
            for (int i = 0; i < mesh.length; i += 3)
            {
                root.transformPosition(point.set(mesh[i], mesh[i + 1], mesh[i + 2]));
                mesh[i] = point.x; mesh[i + 1] = point.y; mesh[i + 2] = point.z;
            }
        }
        return meshes;
    }
}
