package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.HudRecordingClip;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.film.clips.widgets.UIPlacement;
import mchorse.bbs_mod.ui.framework.elements.buttons.*;
import mchorse.bbs_mod.ui.framework.elements.input.*;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.*;
import java.util.stream.IntStream;

public final class UIRecordedHudClip extends UIClip<HudRecordingClip>
{
    private UIPlacement placement;
    private UITrackpad offset, opacity, rotation, fontSize;
    private UIButton line, font;
    private UITextbox text;
    private UIColor color;
    private UIToggle recordedColor;
    private int selected;

    public UIRecordedHudClip(HudRecordingClip clip, IUIClipsDelegate editor) { super(clip, editor); }

    private HudRecordingClip.Text selectedText()
    {
        var texts = clip.texts.getList();
        return texts.isEmpty() ? null : texts.get(Math.min(selected, texts.size() - 1));
    }

    @Override protected void registerUI()
    {
        super.registerUI();
        placement = new UIPlacement(new Placement(), p -> editor.editMultiple(clip.placement, v -> v.set(p.copy())));
        offset = new UITrackpad(v -> editor.editMultiple(clip.offset, value -> value.set(v.floatValue()))).limit(0);
        opacity = new UITrackpad(v -> editor.editMultiple(clip.opacity, value -> value.set(v.floatValue()))).limit(0, 1);
        rotation = new UITrackpad(v -> editor.editMultiple(clip.rotation, value -> value.set(v.floatValue())));
        line = new UIButton(IKey.constant("Choose text"), b ->
        {
            var labels = IntStream.range(0, clip.texts.getList().size()).mapToObj(i -> (i + 1) + ": " + clip.texts.getList().get(i).text.get()).toList();
            UIOverlay.addOverlay(getContext(), new UIStringOverlayPanel(IKey.constant("Recorded text"), false, labels, label ->
            {
                selected = labels.indexOf(label);
                editor.fillData();
            }));
        });
        text = new UITextbox(32767, value -> { var t = selectedText(); if (t != null) editor.editMultiple(t.text, v -> v.set(value)); });
        color = new UIColor(value -> { var t = selectedText(); if (t != null) editor.editMultiple(t.color, v -> v.set(value)); }).withAlpha();
        recordedColor = new UIToggle(IKey.constant("Use recorded colors"), b ->
        {
            var t = selectedText();
            if (t != null) editor.editMultiple(t.recordedColor, v -> v.set(b.getValue()));
            editor.fillData();
        });
        font = new UIButton(IKey.constant("Choose font"), b ->
        {
            var t = selectedText();
            if (t == null) return;
            UIOverlay.addOverlay(getContext(), UIStringOverlayPanel.links(IKey.constant("Font (empty = Minecraft)"), true,
                mchorse.bbs_mod.fonts.FontManager.getFontLinks(), link -> editor.editMultiple(t.font, v -> v.set(link))).set(t.font.get()));
        });
        fontSize = new UITrackpad(value -> { var t = selectedText(); if (t != null) editor.editMultiple(t.fontSize, v -> v.set(value.intValue())); })
            .limit(mchorse.bbs_mod.fonts.FontManager.MIN_SIZE, mchorse.bbs_mod.fonts.FontManager.MAX_SIZE).integer();
    }

    @Override protected void registerPanels()
    {
        super.registerPanels();
        panels.add(section(IKey.constant("HUD placement"), placement.fields()));
        panels.add(section(IKey.constant("Rotation (degrees)"), rotation));
        panels.add(section(IKey.constant("Opacity"), opacity));
        panels.add(section(IKey.constant("Source offset (ticks)"), offset));
        panels.add(section(IKey.constant("Recorded text"), line, text, recordedColor, color, font, fontSize));
    }

    @Override public void fillData()
    {
        super.fillData();
        placement.setPlacement(clip.placement.get());
        offset.setValue(clip.offset.get());
        opacity.setValue(clip.opacity.get());
        rotation.setValue(clip.rotation.get());
        var t = selectedText();
        for (var element : java.util.List.of(line, text, recordedColor, color, font, fontSize)) element.setVisible(t != null);
        if (t == null) return;
        line.label = IKey.constant("Text " + (Math.min(selected, clip.texts.getList().size() - 1) + 1) + " / " + clip.texts.getList().size());
        text.setText(t.text.get());
        recordedColor.setValue(t.recordedColor.get());
        color.setColor(t.color.get());
        color.setVisible(!t.recordedColor.get());
        fontSize.setValue(t.fontSize.get());
    }
}
