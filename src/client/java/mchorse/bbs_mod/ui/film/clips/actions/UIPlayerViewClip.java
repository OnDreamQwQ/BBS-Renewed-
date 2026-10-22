package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.PlayerViewClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import java.util.LinkedHashMap;

public final class UIPlayerViewClip extends UIClip<PlayerViewClip>
{
    private UIButton perspective, pose, bed;
    private UIToggle hideHud, recordedFov;
    private UITrackpad distance, fov, offset;
    private UIToggle mountHealth, mountJumping;
    private UITrackpad mountLife, mountMaxLife, mountCharge, mountCooldown;
    private UIButton skin;
    private UIToggle slim, leftHanded, leftSleeve, rightSleeve, formBody;

    public UIPlayerViewClip(PlayerViewClip clip, IUIClipsDelegate editor) { super(clip, editor); }

    @Override protected void registerUI()
    {
        super.registerUI();
        perspective = new UIButton(IKey.EMPTY, b -> choose("Perspective", clip.perspective, new String[][] {
            {"First person", "FIRST_PERSON"}, {"Third person (back)", "THIRD_PERSON_BACK"}, {"Third person (front)", "THIRD_PERSON_FRONT"}}));
        pose = new UIButton(IKey.EMPTY, b -> choose("Body pose", clip.pose, new String[][] {
            {"Follow movement", ""}, {"Sleeping", "SLEEPING"}, {"Standing", "STANDING"}, {"Crouching", "CROUCHING"},
            {"Swimming", "SWIMMING"}, {"Gliding", "FALL_FLYING"}, {"Spin attack", "SPIN_ATTACK"}, {"Dying", "DYING"}}));
        bed = new UIButton(IKey.EMPTY, b -> choose("Bed direction", clip.bedDirection, new String[][] {
            {"South", "SOUTH"}, {"North", "NORTH"}, {"East", "EAST"}, {"West", "WEST"}}));
        hideHud = new UIToggle(IKey.constant("Hide HUD and hand"), b -> editor.editMultiple(clip.hideHud, v -> v.set(b.getValue())));
        recordedFov = new UIToggle(IKey.constant("Use recorded FOV"), b ->
        {
            editor.editMultiple(clip.fov, v -> v.set(b.getValue() ? -1F : 70F));
            editor.fillData();
        });
        distance = new UITrackpad(v -> editor.editMultiple(clip.distance, value -> value.set(v.floatValue()))).limit(0, 64);
        fov = new UITrackpad(v -> editor.editMultiple(clip.fov, value -> value.set(v.floatValue()))).limit(1, 179);
        offset = new UITrackpad(v -> editor.editMultiple(clip.offset, value -> value.set(v.floatValue()))).limit(0);
        mountHealth = new UIToggle(IKey.constant("Show mount hearts"), b -> vehicle(clip.vehicleHud.showHealth, b.getValue() ? 1D : 0D));
        mountJumping = new UIToggle(IKey.constant("Show jump bar"), b -> vehicle(clip.vehicleHud.jumpable, b.getValue() ? 1D : 0D));
        mountLife = new UITrackpad(v -> vehicle(clip.vehicleHud.health, v)).limit(0, 1024);
        mountMaxLife = new UITrackpad(v -> vehicle(clip.vehicleHud.maxHealth, v)).limit(1, 1024);
        mountCharge = new UITrackpad(v -> vehicle(clip.vehicleHud.jump, v)).limit(0, 1);
        mountCooldown = new UITrackpad(v -> vehicle(clip.vehicleHud.cooldown, v)).limit(0).integer();
        skin = new UIButton(IKey.constant("Choose player skin"), b -> mchorse.bbs_mod.ui.framework.elements.input.UITexturePicker.open(
            getContext(), clip.appearance.body.get(), link -> { editor.editMultiple(clip.appearance.body, value -> value.set(link)); editor.fillData(); }));
        slim = new UIToggle(IKey.constant("Slim arms"), b -> editor.editMultiple(clip.appearance.slim, v -> v.set(b.getValue())));
        formBody = new UIToggle(IKey.constant("Use replay model skin"), b -> editor.editMultiple(clip.appearance.formBody, v -> v.set(b.getValue())));
        leftHanded = new UIToggle(IKey.constant("Left handed"), b -> editor.editMultiple(clip.appearance.leftHanded, v -> v.set(b.getValue())));
        leftSleeve = new UIToggle(IKey.constant("Left sleeve"), b -> editor.editMultiple(clip.appearance.leftSleeve, v -> v.set(b.getValue())));
        rightSleeve = new UIToggle(IKey.constant("Right sleeve"), b -> editor.editMultiple(clip.appearance.rightSleeve, v -> v.set(b.getValue())));
    }

    private void vehicle(mchorse.bbs_mod.utils.keyframes.KeyframeChannel<Double> channel, double value)
    {
        editor.editMultiple(clip.vehicleHud, data ->
        {
            var owner = (PlayerViewClip) data.getParent();
            float time = (float) Math.floor(owner.sourceTick(editor.getCursor()));
            if (data.maxHealth.isEmpty())
            {
                for (var valueChannel : new mchorse.bbs_mod.utils.keyframes.KeyframeChannel[] {data.health, data.maxHealth, data.showHealth, data.jumpable, data.jump, data.cooldown})
                    valueChannel.get(valueChannel.insert(time, valueChannel == data.health || valueChannel == data.maxHealth ? 20D : 0D))
                        .getInterpolation().setInterp(mchorse.bbs_mod.utils.interps.Interpolations.CONST);
            }
            var target = (mchorse.bbs_mod.utils.keyframes.KeyframeChannel<Double>) data.get(channel.getId());
            target.get(target.insert(time, value)).getInterpolation().setInterp(mchorse.bbs_mod.utils.interps.Interpolations.CONST);
        });
        editor.fillData();
    }

    private void choose(String title, mchorse.bbs_mod.settings.values.core.ValueString value, String[][] entries)
    {
        var choices = new LinkedHashMap<String, String>();
        for (var entry : entries) choices.put(entry[0], entry[1]);
        var picker = new UIStringOverlayPanel(IKey.constant(title), false, choices.keySet(), label ->
        {
            editor.editMultiple(value, v -> v.set(choices.get(label)));
            editor.fillData();
        });
        UIOverlay.addOverlay(getContext(), picker);
    }

    @Override protected void registerPanels()
    {
        super.registerPanels();
        panels.add(section(IKey.constant("Player view"), perspective, hideHud));
        panels.add(section(IKey.constant("Camera distance"), distance));
        panels.add(section(IKey.constant("Field of view"), recordedFov, fov));
        panels.add(section(IKey.constant("Body pose"), pose, bed));
        panels.add(section(IKey.constant("Source offset (ticks)"), offset));
        panels.add(section(IKey.constant("Mount HUD"), mountHealth, mountJumping));
        panels.add(section(IKey.constant("Mount health / maximum"), mountLife, mountMaxLife));
        panels.add(section(IKey.constant("Jump charge / cooldown"), mountCharge, mountCooldown));
        panels.add(section(IKey.constant("Player appearance"), formBody, skin, slim, leftHanded, leftSleeve, rightSleeve));
    }

    @Override protected void addEnvelopes() {}

    @Override public void fillData()
    {
        super.fillData();
        perspective.label = IKey.constant(switch (clip.perspective.get()) {
            case "THIRD_PERSON_BACK" -> "Third person (back)";
            case "THIRD_PERSON_FRONT" -> "Third person (front)";
            default -> "First person";
        });
        pose.label = IKey.constant(clip.pose.get().isEmpty() ? "Follow movement" : clip.pose.get().toLowerCase(java.util.Locale.ROOT).replace('_', ' '));
        bed.label = IKey.constant("Bed: " + clip.bedDirection.get().toLowerCase(java.util.Locale.ROOT));
        bed.setVisible(clip.pose.get().equals("SLEEPING"));
        hideHud.setValue(clip.hideHud.get());
        recordedFov.setValue(clip.fov.get() < 0F);
        fov.setValue(Math.max(1F, clip.fov.get()));
        fov.setVisible(clip.fov.get() >= 0F);
        distance.setValue(clip.distance.get());
        offset.setValue(clip.offset.get());
        float time = (float) Math.floor(clip.sourceTick(editor.getCursor()));
        mountHealth.setValue(clip.vehicleHud.showHealth.interpolate(time, 0D) >= .5D);
        mountJumping.setValue(clip.vehicleHud.jumpable.interpolate(time, 0D) >= .5D);
        mountLife.setValue(clip.vehicleHud.health.interpolate(time, 0D));
        mountMaxLife.setValue(clip.vehicleHud.maxHealth.interpolate(time, 20D));
        mountCharge.setValue(clip.vehicleHud.jump.interpolate(time, 0D));
        mountCooldown.setValue(clip.vehicleHud.cooldown.interpolate(time, 0D));
        boolean hasSkin = clip.appearance.body.get() != null;
        formBody.setValue(clip.appearance.formBody.get());
        slim.setVisible(hasSkin); leftHanded.setVisible(hasSkin); leftSleeve.setVisible(hasSkin); rightSleeve.setVisible(hasSkin);
        slim.setValue(clip.appearance.slim.get()); leftHanded.setValue(clip.appearance.leftHanded.get());
        leftSleeve.setValue(clip.appearance.leftSleeve.get()); rightSleeve.setValue(clip.appearance.rightSleeve.get());
    }
}
