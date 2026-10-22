package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import mchorse.bbs_mod.utils.keyframes.factories.KeyframeFactories;

/** Editable view interval; all samples are local to the source, independent of seek order. */
public final class PlayerViewClip extends ActionClip
{
    public final ValueString perspective = new ValueString("perspective", "FIRST_PERSON");
    public final ValueString pose = new ValueString("pose", "");
    public final ValueString bedDirection = new ValueString("bed_direction", "SOUTH");
    public final ValueBoolean hideHud = new ValueBoolean("hide_hud", false);
    public final ValueBoolean recordedSwings = new ValueBoolean("recorded_swings", false);
    public final ValueString recordedPose = new ValueString("recorded_pose", "");
    public final ValueFloat recordedScale = new ValueFloat("recorded_scale", 1F, .001F, 64F);
    public final ValueFloat distance = new ValueFloat("distance", 4F, 0F, 64F);
    public final ValueFloat offset = new ValueFloat("source_offset", 0F, 0F, Float.MAX_VALUE);
    public final ValueFloat fov = new ValueFloat("fov_override", -1F, -1F, 179F);
    public final KeyframeChannel<Double> eye = new KeyframeChannel<>("eye_height", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> fieldOfView = new KeyframeChannel<>("field_of_view", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> handFieldOfView = new KeyframeChannel<>("hand_field_of_view", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> walk = new KeyframeChannel<>("walk_phase", KeyframeFactories.DOUBLE);
    public final KeyframeChannel<Double> bob = new KeyframeChannel<>("view_bob", KeyframeFactories.DOUBLE);
    public final RecordedHandMotion hands = new RecordedHandMotion();
    public final RecordedHudClock hudClock = new RecordedHudClock();
    public final RecordedVehicleHud vehicleHud = new RecordedVehicleHud();
    public final RecordedAppearance appearance = new RecordedAppearance();

    public PlayerViewClip()
    {
        add(perspective); add(pose); add(bedDirection); add(hideHud);
        add(distance); add(offset); add(fov); add(eye); add(fieldOfView);
        add(handFieldOfView); add(walk); add(bob);
        add(hands);
        add(hudClock);
        add(vehicleHud);
        add(appearance);
        add(recordedSwings);
        add(recordedPose); add(recordedScale);
    }

    public float sourceTick(float tick) { return offset.get() + tick - this.tick.get(); }
    @Override public boolean isClient() { return true; }
    @Override public void shiftLeft(int tick) { offset.set(Math.max(0F, offset.get() + tick - this.tick.get())); }
    @Override protected void breakDownClip(Clip original, int ticks)
    {
        super.breakDownClip(original, ticks);
        offset.set(((PlayerViewClip) original).offset.get() + ticks);
    }
    @Override protected Clip create() { return new PlayerViewClip(); }
}
