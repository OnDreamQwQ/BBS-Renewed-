package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Native HUD history sampled before extraction; source offsets also retime blinking. */
public final class RecordedHudClock extends ValueGroup
{
    public final KeyframeChannel<Double> tick = number("tick");
    public final KeyframeChannel<Double> lastHealth = number("last_health");
    public final KeyframeChannel<Double> displayHealth = number("display_health");
    public final KeyframeChannel<Double> healthAge = number("health_age_ms");
    public final KeyframeChannel<Double> blinkRemaining = number("blink_remaining");

    public RecordedHudClock()
    {
        super("hud_clock");
        add(tick); add(lastHealth); add(displayHealth); add(healthAge); add(blinkRemaining);
    }

    private static KeyframeChannel<Double> number(String id) { return new KeyframeChannel<>(id, KeyframeFactories.DOUBLE); }
}
