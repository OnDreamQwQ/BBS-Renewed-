package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.settings.values.core.ValuePlacement;
import mchorse.bbs_mod.settings.values.core.ValueString;
import mchorse.bbs_mod.settings.values.numeric.ValueFloat;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.utils.clips.Clip;

/** Recorded foreground pixels; evaluated by GuiRecordingPlayback without opening a live screen. */
public class GuiRecordingClip extends ActionClip
{
    public final ValueString source = new ValueString("source", "");
    public final ValuePlacement placement = new ValuePlacement("placement", new Placement());
    public final ValueFloat offset = new ValueFloat("offset", 0F, 0F, Float.MAX_VALUE);
    public final ValueFloat opacity = new ValueFloat("opacity", 1F, 0F, 1F);
    public final ValueFloat blur = new ValueFloat("blur", -1F, -1F, 20F);
    public final ValueBoolean backdropFollowsMenu = new ValueBoolean("backdrop_follows_menu", false);

    public GuiRecordingClip()
    {
        this.add(source);
        this.add(placement);
        this.add(offset);
        this.add(opacity);
        this.add(blur);
        this.add(backdropFollowsMenu);
    }

    @Override
    public boolean isClient() { return true; }

    @Override
    public void shiftLeft(int ticks)
    {
        this.offset.set(Math.max(0F, this.offset.get() + ticks - this.tick.get()));
    }

    @Override
    protected void breakDownClip(Clip original, int ticks)
    {
        super.breakDownClip(original, ticks);
        this.offset.set(((GuiRecordingClip) original).offset.get() + ticks);
    }

    @Override
    protected Clip create() { return new GuiRecordingClip(); }
}
