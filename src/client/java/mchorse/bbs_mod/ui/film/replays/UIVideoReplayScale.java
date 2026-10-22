package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayScaleKeyframes;
import mchorse.bbs_mod.forms.forms.VideoForm;
import org.joml.Vector3f;

/** Video placement scales outside the form, preserving the imported plane's aspect ratio. */
final class UIVideoReplayScale
{
    static boolean supports(Replay replay)
    {
        return replay != null && replay.form.get() instanceof VideoForm
            && replay.keyframes instanceof ReplayScaleKeyframes;
    }

    static void load(Replay replay, float filmTick, Vector3f target)
    {
        target.set(1F);
        if (!supports(replay)) return;
        float tick = replay.getTick((int) filmTick) + filmTick - (int) filmTick;
        ReplayScaleKeyframes frames = (ReplayScaleKeyframes) replay.keyframes;
        target.set(frames.scaleX.interpolate(tick, 1D).floatValue(),
            frames.scaleY.interpolate(tick, 1D).floatValue(), frames.scaleZ.interpolate(tick, 1D).floatValue());
    }
}
