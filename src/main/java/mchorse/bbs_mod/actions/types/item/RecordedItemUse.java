package mchorse.bbs_mod.actions.types.item;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.mc.ValueItemStack;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;

public final class RecordedItemUse extends ValueGroup
{
    public final ValueString phase = new ValueString("phase", "use");
    public final ValueInt ticks = new ValueInt("use_ticks", 0, 0, Integer.MAX_VALUE);
    public final ValueInt food = new ValueInt("food_level", 20, 0, 20);
    public final ValueBoolean creative = new ValueBoolean("creative", false);
    public final ValueItemStack projectile = new ValueItemStack("projectile");

    public RecordedItemUse()
    {
        super("item_use");
        add(phase); add(ticks); add(food); add(creative); add(projectile);
    }
}
