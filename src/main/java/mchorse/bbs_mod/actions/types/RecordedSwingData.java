package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueInt;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.SwingAnimationType;
import net.minecraft.world.item.component.SwingAnimation;

/** Native swing descriptor and measured progress, instead of assuming six ticks/main hand. */
public final class RecordedSwingData extends ValueGroup
{
    public final ValueBoolean recorded = new ValueBoolean("recorded", false);
    public final ValueString hand = new ValueString("hand", "MAIN_HAND");
    public final ValueString animation = new ValueString("animation", "WHACK");
    public final ValueInt baseDuration = new ValueInt("base_duration", 6, 0, Integer.MAX_VALUE);
    public final ValueInt duration = new ValueInt("duration", 6, 0, Integer.MAX_VALUE);
    public final ValueFloat offset = new ValueFloat("offset", 0F, 0F, Float.MAX_VALUE);
    public final ValueFloat speed = new ValueFloat("speed", 1F, .05F, 8F);
    public final KeyframeChannel<Double> progress = new KeyframeChannel<>("progress", KeyframeFactories.DOUBLE);

    public RecordedSwingData()
    {
        super("native_swing");
        add(recorded); add(hand); add(animation); add(baseDuration); add(duration); add(offset); add(speed); add(progress);
    }

    public LivingEntity.SwingDescription description()
    {
        return new LivingEntity.SwingDescription(InteractionHand.valueOf(hand.get()),
            new SwingAnimation(SwingAnimationType.valueOf(animation.get()), baseDuration.get()), duration.get());
    }

    public float progress(float tick)
    {
        if (progress.isEmpty()) throw new IllegalStateException("Recorded swing has no progress samples");
        return progress.interpolate(offset.get() + tick * speed.get()).floatValue();
    }

    public boolean covers(float tick)
    {
        if (progress.isEmpty()) throw new IllegalStateException("Recorded swing has no progress samples");
        return offset.get() + tick * speed.get() >= progress.getKeyframes().getFirst().getTick();
    }
}
