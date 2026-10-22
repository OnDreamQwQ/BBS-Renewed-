package mchorse.bbs_mod.ui.film;

import com.mcstudio.nano.NanoDesign;
import com.mcstudio.nano.NanoFlaeche;
import com.mcstudio.nano.NanoStifte;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.settings.values.base.BaseValue;

/** Existing replay ground-shadow setting in the visible Properties area. */
public final class ReplayShadowSwitch
{
    private ReplayShadowSwitch() {}

    public static float draw(long vg, NanoFlaeche surface, float x, float y,
        float width, float scale, Replay replay)
    {
        float size = 12F * scale;
        float middle = y + 8F * scale;
        boolean enabled = replay.shadow.get();

        NanoStifte.widget(vg, x, middle - size / 2F, size, size, 3F * scale,
            enabled ? NanoDesign.BLAU : NanoDesign.FELD, scale);

        if (enabled)
        {
            NanoStifte.linie(vg, x + 3F * scale, middle, x + 5F * scale,
                middle + 2.5F * scale, 1.6F * scale, 0xFFFFFF);
            NanoStifte.linie(vg, x + 5F * scale, middle + 2.5F * scale,
                x + 9F * scale, middle - 2.5F * scale, 1.6F * scale, 0xFFFFFF);
        }

        NanoStifte.text(vg, NanoDesign.SANS, 11F * scale, x + size + 7F * scale,
            middle + 3.5F * scale, NanoDesign.TXT, "Ground shadow", null);
        surface.zone("replay-shadow", x, y, width, 18F * scale, () ->
        {
            BaseValue.edit(replay.shadow, value -> value.set(!value.get()));
            surface.neuMalen();
        }, "Show or hide the selected replay's ground shadow", "");

        return y + 20F * scale;
    }
}
