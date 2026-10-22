package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.cubic.ModelInstance;
import mchorse.bbs_mod.film.BaseFilmController;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.forms.renderers.ModelFormRenderer;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;

/** The evaluated body pivot, including form transforms and animated root motion. */
final class ReplayGizmoPivot
{
    private ReplayGizmoPivot() {}

    static Vector3d position(IEntity entity, Replay replay, float transition)
    {
        Vector3d fallback = new Vector3d(entity.getX(), entity.getY(), entity.getZ());
        if (replay == null || replay.relative.get() || entity.getForm() == null) return fallback;

        String bone = "";
        if (entity.getForm() instanceof ModelForm form)
        {
            ModelInstance model = ModelFormRenderer.getModel(form);
            if (model == null) return fallback;
            String anchor = model.getAnchor();
            if (anchor != null && model.model.getAllGroupKeys().contains(anchor)) bone = anchor;
        }

        UIFilmPanel panel = BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        Matrix4f matrix = BaseFilmController.getBoneCompositeMatrix(
            panel.getController().getEntities(), entity, replay, 0D, 0D, 0D, transition, bone, true);
        return matrix == null ? fallback : new Vector3d(matrix.getTranslation(new Vector3f()));
    }
}
