package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Summary and collapsed groups contain a column of keys, not just the first hit key. */
public final class PreviewAggregate
{
    @FunctionalInterface
    public interface Evaluate
    {
        Form apply(UIKeyframeSheet sheet, Keyframe key, Object value);
    }

    private final List<Keyframe> keys;
    private final List<PreviewRegions.Tile> tiles = new ArrayList<>();
    private final Map<String, String> changes = new LinkedHashMap<>();
    private boolean ready = true;

    public PreviewAggregate(List<Pair<UIKeyframeSheet, Keyframe>> column, Evaluate evaluate)
    {
        this.keys = column.stream().map(pair -> pair.b).toList();
        Map<Form, Form> forms = new IdentityHashMap<>();
        Map<Form, Map<String, Form>> references = new IdentityHashMap<>();
        for (Pair<UIKeyframeSheet, Keyframe> pair : column)
        {
            UIKeyframeSheet sheet = pair.a;
            Keyframe key = pair.b;
            if (key.getFactory() != KeyframeFactories.POSE && key.getFactory() != KeyframeFactories.POSE_TRANSFORM) continue;
            Form owner = sheet.form != null ? sheet.form : sheet.property == null ? null : FormUtils.getForm(sheet.property);
            if (owner == null) continue;
            Form form = forms.computeIfAbsent(owner, ignored -> evaluate.apply(sheet, key, key.getValue()));
            if (form == null) continue;
            this.changes.putAll(PreviewComparison.changes(sheet, key));
            references.computeIfAbsent(form, ignored -> new LinkedHashMap<>()).putAll(
                PreviewComparison.references(sheet, key, value -> evaluate.apply(sheet, key, value)));
        }
        for (Form form : forms.values())
        {
            if (form == null) continue;
            PreviewRegions.prepare(form, references.getOrDefault(form, Map.of()));
            if (form instanceof ModelForm && !PreviewRegions.ready(form)) this.ready = false;
            this.tiles.addAll(PreviewRegions.get(form));
        }
    }

    public boolean matches(List<Pair<UIKeyframeSheet, Keyframe>> column)
    {
        return this.ready && this.keys.equals(column.stream().map(pair -> pair.b).toList());
    }

    public List<PreviewRegions.Tile> tiles()
    {
        return this.tiles;
    }

    public String label()
    {
        return KeyVorschauFokus.zeile(this.changes);
    }
}
