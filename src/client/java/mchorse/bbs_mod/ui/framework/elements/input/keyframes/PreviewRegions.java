package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A whole-model reference plus independently framed local changes, including beneath root motion. */
public final class PreviewRegions
{
    public record Tile(Form form, String label) {}
    private record Region(PreviewBounds bounds, String label) {}
    private static final Map<Form, List<Tile>> TILES = new java.util.WeakHashMap<>();
    private static Map<Form, Integer> anchors;
    private static Map<Form, org.joml.Vector3f> normals;

    private PreviewRegions() {}

    public static void orient(Form form, int x)
    {
        if (anchors == null) anchors = new java.util.WeakHashMap<>();
        anchors.putIfAbsent(form, x);
    }

    public static int anchor(Form form, int fallback)
    {
        return anchors == null ? fallback : anchors.getOrDefault(form, fallback);
    }

    public static org.joml.Vector3f normal(Form form)
    {
        return normals == null ? null : normals.get(form);
    }

    public static List<Tile> get(Form form)
    {
        return TILES.getOrDefault(form, List.of(new Tile(form, "Pose")));
    }

    public static boolean ready(Form form)
    {
        return TILES.containsKey(form);
    }

    public static void prepare(Form form, Map<String, Form> references)
    {
        if (!(form instanceof ModelForm model)) return;
        List<float[]> positions = PreviewGeometry.capture(model);
        PreviewBounds whole = PreviewBounds.of(positions, null);
        if (!whole.valid()) return;
        List<Region> regions = new ArrayList<>();
        Map<PreviewBounds, Float> originalSizes = new java.util.IdentityHashMap<>();
        for (Map.Entry<String, Form> entry : references.entrySet())
        {
            if (!(entry.getValue() instanceof ModelForm reference)) continue;
            PreviewBounds changed = PreviewBounds.of(positions, PreviewGeometry.capture(reference));
            if (changed.valid() && changed.diameter() < whole.diameter() * .7F)
            {
                regions.add(new Region(changed, entry.getKey()));
                originalSizes.put(changed, changed.diameter());
            }
        }
        /* Share close-ups at the same scale, without swallowing fingers in a larger arm region. */
        for (int i = 0; i < regions.size(); i++)
        {
            for (int j = i + 1; j < regions.size(); j++)
            {
                Region a = regions.get(i), b = regions.get(j);
                float smaller = Math.min(originalSizes.get(a.bounds), originalSizes.get(b.bounds));
                if (!a.bounds.overlaps(b.bounds) || a.bounds.unionDiameter(b.bounds) > smaller * 2F) continue;
                a.bounds.include(b.bounds);
                originalSizes.put(a.bounds, smaller);
                regions.set(i, new Region(a.bounds, a.label + ", " + b.label));
                regions.remove(j);
                i = -1;
                break;
            }
        }
        List<Tile> tiles = new ArrayList<>();
        Form overview = copyEvaluated(form);
        KeyVorschauFokus.setzen(overview, whole.center(), whole.diameter());
        if (normals == null) normals = new java.util.WeakHashMap<>();
        normals.put(overview, whole.viewDirection());
        tiles.add(new Tile(overview, "Overview"));
        for (Region region : regions)
        {
            Form detail = copyEvaluated(form);
            KeyVorschauFokus.setzen(detail, region.bounds.center(), region.bounds.diameter());
            org.joml.Vector3f direction = region.bounds.normal();
            normals.put(detail, direction == null ? region.bounds.viewDirection() : direction);
            tiles.add(new Tile(detail, region.label));
        }
        TILES.put(form, tiles);
    }

    private static Form copyEvaluated(Form form)
    {
        Form copy = FormUtils.copy(form);
        copyRuntime(form, copy);
        return copy;
    }

    private static void copyRuntime(mchorse.bbs_mod.settings.values.base.BaseValueGroup from,
                                    mchorse.bbs_mod.settings.values.base.BaseValueGroup to)
    {
        /* Form serialization deliberately writes original values. A thumbnail must retain this tick's
         * evaluated runtime pose/overlays as well, otherwise its bounds frame a different mesh. */
        for (mchorse.bbs_mod.settings.values.base.BaseValue value : from.getAll())
        {
            mchorse.bbs_mod.settings.values.base.BaseValue counterpart = to.get(value.getId());
            if (value instanceof mchorse.bbs_mod.settings.values.base.BaseValueBasic source && source.getRuntimeValue() != null
                && counterpart instanceof mchorse.bbs_mod.settings.values.base.BaseValueBasic target)
            {
                Object runtime = source.getRuntimeValue();
                if (source instanceof mchorse.bbs_mod.settings.values.base.BaseKeyframeFactoryValue keyed)
                    runtime = keyed.getFactory().copy(runtime);
                target.setRuntimeValue(runtime);
            }
            if (value instanceof mchorse.bbs_mod.settings.values.base.BaseValueGroup source
                && counterpart instanceof mchorse.bbs_mod.settings.values.base.BaseValueGroup target)
                copyRuntime(source, target);
        }
    }
}
