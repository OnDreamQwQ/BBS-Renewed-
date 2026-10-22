package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.GuiRecordingClip;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.clips.widgets.UIPlacement;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;

/** Visual intervals have placement and fades, rather than a server action's repeat frequency. */
public final class UIRecordedMenuClip extends UIClip<GuiRecordingClip>
{
    private UIPlacement placement;
    private UITrackpad offset, opacity, blur;
    private mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle recordedBlur, moveBackdrop;

    public UIRecordedMenuClip(GuiRecordingClip clip, IUIClipsDelegate editor) { super(clip, editor); }

    @Override
    protected void registerUI()
    {
        super.registerUI();
        placement = new UIPlacement(new Placement(), p -> editor.editMultiple(clip.placement, v -> v.set(p.copy())));
        offset = new UITrackpad(v -> editor.editMultiple(clip.offset, value -> value.set(v.floatValue()))).limit(0);
        opacity = new UITrackpad(v -> editor.editMultiple(clip.opacity, value -> value.set(v.floatValue()))).limit(0, 1);
        blur = new UITrackpad(v -> editor.editMultiple(clip.blur, value -> value.set(v.floatValue()))).limit(0, 20);
        recordedBlur = new mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle(IKey.constant("Use recorded blur"), toggle ->
        {
            editor.editMultiple(clip.blur, value -> value.set(toggle.getValue() ? -1F : 5F));
            editor.fillData();
        });
        moveBackdrop = new mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle(IKey.constant("Move background with menu"),
            toggle -> editor.editMultiple(clip.backdropFollowsMenu, value -> value.set(toggle.getValue())));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();
        panels.add(section(IKey.constant("Source offset (ticks)"), offset));
        panels.add(section(IKey.constant("Opacity"), opacity));
        panels.add(section(IKey.constant("Background"), recordedBlur, blur, moveBackdrop));
        panels.add(section(IKey.constant("Menu placement"), placement.fields()));
    }

    @Override
    protected void addEnvelopes()
    {
        panels.add(section(IKey.constant("Recorded menu"),
            new mchorse.bbs_mod.ui.framework.elements.buttons.UIButton(IKey.constant("Choose recording"), this::chooseSource)));
        super.addEnvelopes();
    }

    private void chooseSource(mchorse.bbs_mod.ui.framework.elements.buttons.UIButton button)
    {
        RecordedMenuSourcePicker.open(this);
    }

    @Override
    public void fillData()
    {
        super.fillData();
        placement.setPlacement(clip.placement.get());
        offset.setValue(clip.offset.get());
        opacity.setValue(clip.opacity.get());
        recordedBlur.setValue(clip.blur.get() < 0F);
        blur.setValue(Math.max(0F, clip.blur.get()));
        blur.setVisible(clip.blur.get() >= 0F);
        moveBackdrop.setValue(clip.backdropFollowsMenu.get());
    }
}
