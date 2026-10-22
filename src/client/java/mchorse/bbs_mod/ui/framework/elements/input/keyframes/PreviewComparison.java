package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.film.replays.PerLimbService;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

public final class PreviewComparison
{
    private PreviewComparison() {}

    public static Map<String, String> changes(UIKeyframeSheet sheet, Keyframe key)
    {
        Object value = key.getValue(), previous = previous(sheet, key);
        if (value instanceof Pose pose)
            return KeyVorschauFokus.geaendert(pose, previous instanceof Pose before ? before : null);
        Map<String, String> changes = new LinkedHashMap<>();
        PerLimbService.PoseBonePath path = PerLimbService.parsePoseBonePath(sheet.id);
        if (path != null && value instanceof Transform transform)
        {
            String text = KeyVorschauFokus.unterschied(transform, previous instanceof Transform before ? before : null);
            if (text != null) changes.put(path.bone(), text);
        }
        return changes;
    }

    public static void prepare(Form form, UIKeyframeSheet sheet, Keyframe key, Function<Object, Form> evaluate)
    {
        PreviewRegions.prepare(form, references(sheet, key, evaluate));
    }

    public static Map<String, Form> references(UIKeyframeSheet sheet, Keyframe key, Function<Object, Form> evaluate)
    {
        Map<String, Form> references = new LinkedHashMap<>();
        Object value = key.getValue(), previous = previous(sheet, key);
        for (String bone : changes(sheet, key).keySet())
        {
            Object reference = previous == null ? new PoseTransform() : previous;
            if (value instanceof Pose pose)
            {
                Pose counterfactual = pose.copy();
                PoseTransform before = previous instanceof Pose p ? p.transforms.get(bone) : null;
                if (before == null) counterfactual.transforms.remove(bone);
                else counterfactual.transforms.put(bone, (PoseTransform) before.copy());
                reference = counterfactual;
            }
            references.put(bone, evaluate.apply(reference));
        }
        return references;
    }

    private static Object previous(UIKeyframeSheet sheet, Keyframe key)
    {
        List<?> keys = sheet.channel.getKeyframes();
        int index = keys.indexOf(key);
        return index > 0 ? ((Keyframe) keys.get(index - 1)).getValue() : null;
    }
}
