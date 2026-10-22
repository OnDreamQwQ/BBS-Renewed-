package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.world.item.ItemStack;

/** Relative hand lag follows subsequent actor edits; cached items retain Vanilla's lowering transition. */
public final class RecordedHandMotion extends ValueGroup
{
    public final KeyframeChannel<Double> pitchLag = numeric("pitch_lag"), yawLag = numeric("yaw_lag");
    public final KeyframeChannel<Double> main = numeric("main_height"), oldMain = numeric("old_main_height");
    public final KeyframeChannel<Double> off = numeric("off_height"), oldOff = numeric("old_off_height");
    public final KeyframeChannel<ItemStack> mainItem = new KeyframeChannel<>("main_item", KeyframeFactories.ITEM_STACK);
    public final KeyframeChannel<ItemStack> offItem = new KeyframeChannel<>("off_item", KeyframeFactories.ITEM_STACK);

    public RecordedHandMotion()
    {
        super("hand_motion");
        add(pitchLag); add(yawLag); add(main); add(oldMain); add(off); add(oldOff); add(mainItem); add(offItem);
    }

    private static KeyframeChannel<Double> numeric(String id) { return new KeyframeChannel<>(id, KeyframeFactories.DOUBLE); }
}
