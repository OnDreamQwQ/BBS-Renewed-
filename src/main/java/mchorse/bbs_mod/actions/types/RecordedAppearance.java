package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueLink;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;

/** A local skin asset keeps a take independent of the observer's profile and online skin cache. */
public final class RecordedAppearance extends ValueGroup
{
    public final ValueString signature = new ValueString("signature", "");
    public final ValueLink body = new ValueLink("body", null);
    public final ValueLink cape = new ValueLink("cape", null), elytra = new ValueLink("elytra", null);
    public final mchorse.bbs_mod.settings.values.numeric.ValueInt parts = new mchorse.bbs_mod.settings.values.numeric.ValueInt("model_parts", 127, 0, 127);
    public final ValueBoolean slim = new ValueBoolean("slim", false);
    public final ValueBoolean formBody = new ValueBoolean("form_body", false);
    public final ValueBoolean leftHanded = new ValueBoolean("left_handed", false);
    public final ValueBoolean leftSleeve = new ValueBoolean("left_sleeve", true), rightSleeve = new ValueBoolean("right_sleeve", true);

    public RecordedAppearance()
    {
        super("appearance");
        add(signature); add(body); add(slim); add(leftHanded); add(leftSleeve); add(rightSleeve);
        add(cape); add(elytra); add(parts); add(formBody);
    }
}
