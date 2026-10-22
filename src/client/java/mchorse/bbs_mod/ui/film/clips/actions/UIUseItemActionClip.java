package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.actions.types.item.UseItemActionClip;
import mchorse.bbs_mod.ui.UIKeys;
import mchorse.bbs_mod.ui.film.IUIClipsDelegate;
import mchorse.bbs_mod.ui.forms.editors.panels.widgets.UIItemStack;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
public class UIUseItemActionClip extends UIActionClip<UseItemActionClip>
{
    public UIToggle hand;
    public UIItemStack itemStack;
    private mchorse.bbs_mod.ui.framework.elements.buttons.UIButton phase;
    private mchorse.bbs_mod.ui.framework.elements.input.UITrackpad useTicks;
    private UIItemStack projectile;
    private UIToggle creative;

    public UIUseItemActionClip(UseItemActionClip clip, IUIClipsDelegate editor)
    {
        super(clip, editor);
    }

    @Override
    protected void registerUI()
    {
        super.registerUI();

        this.hand = new UIToggle(UIKeys.ACTIONS_ITEM_MAIN_HAND, (b) -> this.editor.editMultiple(this.clip.hand, (v) -> v.set(b.getValue())));
        this.itemStack = new UIItemStack((stack) -> this.clip.itemStack.set(stack));
        var data = clip.recorded();
        phase = new mchorse.bbs_mod.ui.framework.elements.buttons.UIButton(mchorse.bbs_mod.l10n.keys.IKey.EMPTY, b ->
        {
            String next = switch (data.phase.get()) { case "use" -> "release"; case "release" -> "finish"; default -> "use"; };
            editor.editMultiple(data.phase, value -> value.set(next));
            editor.fillData();
        });
        useTicks = new mchorse.bbs_mod.ui.framework.elements.input.UITrackpad(v -> editor.editMultiple(data.ticks, value -> value.set(v.intValue()))).limit(0).integer();
        projectile = new UIItemStack(stack -> editor.editMultiple(data.projectile, value -> value.set(stack)));
        creative = new UIToggle(mchorse.bbs_mod.l10n.keys.IKey.constant("Creative item use"), b -> editor.editMultiple(data.creative, value -> value.set(b.getValue())));
    }

    @Override
    protected void registerPanels()
    {
        super.registerPanels();

        this.panels.add(this.hand);
        this.panels.add(this.section(UIKeys.ACTIONS_ITEM_STACK, this.itemStack));
        panels.add(section(mchorse.bbs_mod.l10n.keys.IKey.constant("Item use phase"), phase, creative));
        panels.add(section(mchorse.bbs_mod.l10n.keys.IKey.constant("Use duration (ticks)"), useTicks));
        panels.add(section(mchorse.bbs_mod.l10n.keys.IKey.constant("Projectile / ammunition"), projectile));
    }

    @Override
    public void fillData()
    {
        super.fillData();

        this.hand.setValue(this.clip.hand.get());
        this.itemStack.setStack(this.clip.itemStack.get());
        var data = clip.recorded();
        phase.label = mchorse.bbs_mod.l10n.keys.IKey.constant(switch (data.phase.get()) {
            case "release" -> "Release"; case "finish" -> "Finish"; default -> "Use";
        });
        useTicks.setValue(data.ticks.get());
        useTicks.setVisible(!data.phase.get().equals("use"));
        projectile.setStack(data.projectile.get());
        creative.setValue(data.creative.get());
    }
}
