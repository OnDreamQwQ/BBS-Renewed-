package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.ui.framework.UIContext;

/**
 * A timeline with a playhead that can sit between two ticks. Its getTick() stays the whole
 * tick (auto keys, live columns read it); keys duplicated at the playhead take this exact time
 * instead (BBS FS b230af806, Wemppy4/bbs-fs, MIT).
 */
public interface IPlayhead
{
    public float getPlayheadTick(UIContext context);
}
