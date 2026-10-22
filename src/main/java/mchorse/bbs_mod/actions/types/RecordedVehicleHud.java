package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Independent of the mount actor: deleting a scene horse must not replace the recorded HUD. */
public final class RecordedVehicleHud extends ValueGroup
{
    public final KeyframeChannel<Double> health = number("health"), maxHealth = number("max_health");
    public final KeyframeChannel<Double> showHealth = number("show_health"), jumpable = number("jumpable");
    public final KeyframeChannel<Double> jump = number("jump_charge"), cooldown = number("jump_cooldown");

    public RecordedVehicleHud()
    {
        super("vehicle_hud");
        add(health); add(maxHealth); add(showHealth); add(jumpable); add(jump); add(cooldown);
    }

    private static KeyframeChannel<Double> number(String id) { return new KeyframeChannel<>(id, KeyframeFactories.DOUBLE); }
}
