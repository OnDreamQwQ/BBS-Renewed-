package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.actions.types.*;
import mchorse.bbs_mod.film.Film;
import net.minecraft.client.Minecraft;

/** Recorded overlays own these pixels; the observer's current mod/chat state must not cover them. */
final class HudPlaybackFiltering
{
    private HudPlaybackFiltering() {}

    static boolean active()
    {
        if (BBSModClient.getFilms().getRecorder() != null) return false;
        var context = GuiRecordingPlayback.context();
        if (context == null || context.clips == null || !(context.clips.getParent() instanceof Film film)) return false;
        for (var replay : film.replays.getList())
        {
            if (!replay.enabled.get()) continue;
            if (replay.get("recorded_hud") instanceof mchorse.bbs_mod.settings.values.numeric.ValueBoolean flag && flag.get()) return true;
            int tick = replay.getTick(context.ticks);
            for (var action : replay.actions.get())
            {
                if (!action.enabled.get() || !action.isInside(tick)) continue;
                if (action instanceof HudRecordingClip) return true;
            }
        }
        return false;
    }

    static void filter()
    {
        if (!active()) return;
        var state = ((mchorse.bbs_mod.mixin.client.GuiRenderStateAccessor) Minecraft.getInstance().gui).bbs$getGuiRenderState();
        GuiScreenState.retain(state, value -> HudCaptureScopes.preserved(value) || GuiOperatorHud.excluded(value));
    }

    static void extract(net.minecraft.client.gui.GuiGraphicsExtractor graphics, Runnable draw)
    {
        boolean tracked = mchorse.bbs_mod.camera.clips.misc.TrackerClientClip.currentEntity != null;
        if (tracked) com.afrobama.blendertransform.HudZeichnenLogik.mirrorStatus();
        try
        {
            if (!active()) { draw.run(); return; }
            var state = ((mchorse.bbs_mod.mixin.client.GuiGraphicsExtractorAccessor) graphics).bbs$getGuiRenderState();
            var before = HudCaptureScopes.elements(state);
            try { draw.run(); }
            finally { GuiScreenState.retain(state, value -> before.contains(value) || HudCaptureScopes.preserved(value)); }
        }
        finally { if (tracked) com.afrobama.blendertransform.HudZeichnenLogik.restoreStatus(); }
    }
}
