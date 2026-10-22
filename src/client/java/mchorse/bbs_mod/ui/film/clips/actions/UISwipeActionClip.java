package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.SwipeActionClip;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

public class UISwipeActionClip extends UIClip<SwipeActionClip>
{
    private UIToggle offhand;
    private UIButton animation;
    private UITrackpad frequency, offset, speed;
    public UISwipeActionClip(SwipeActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override protected void registerUI()
    {
        super.registerUI();
        var data = clip.recorded();
        offhand = new UIToggle(IKey.constant("Offhand"), b -> editor.editMultiple(data.hand, v -> v.set(b.getValue() ? "OFF_HAND" : "MAIN_HAND")));
        animation = new UIButton(IKey.EMPTY, b ->
        {
            var types = net.minecraft.world.item.SwingAnimationType.values();
            int next = (net.minecraft.world.item.SwingAnimationType.valueOf(data.animation.get()).ordinal() + 1) % types.length;
            editor.editMultiple(data.animation, v -> v.set(types[next].name()));
            editor.fillData();
        });
        offset = new UITrackpad(v -> editor.editMultiple(data.offset, value -> value.set(v.floatValue()))).limit(0);
        speed = new UITrackpad(v -> editor.editMultiple(data.speed, value -> value.set(v.floatValue()))).limit(.05, 8);
        frequency = new UITrackpad(v -> editor.editMultiple(clip.frequency, value -> value.set(v.intValue()))).limit(0).integer();
    }

    @Override protected void registerPanels()
    {
        super.registerPanels();
        if (clip.recorded().recorded.get())
        {
            panels.add(section(IKey.constant("Recorded swing"), offhand, animation));
            panels.add(section(IKey.constant("Playback speed"), speed));
            panels.add(section(IKey.constant("Source offset (ticks)"), offset));
        }
        else panels.add(section(mchorse.bbs_mod.ui.UIKeys.ACTIONS_FREQUENCY, frequency));
    }

    @Override protected void addEnvelopes() {}

    @Override public void fillData()
    {
        super.fillData();
        var data = clip.recorded();
        offhand.setValue(data.hand.get().equals("OFF_HAND"));
        animation.label = IKey.constant("Animation: " + data.animation.get().toLowerCase(java.util.Locale.ROOT));
        offset.setValue(data.offset.get());
        speed.setValue(data.speed.get());
        frequency.setValue(clip.frequency.get());
    }
}
