package mchorse.bbs_mod.ui.film.replays.multi;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmPreview;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.utils.UILabel;

/** One active timeline remains visible; its edits are applied to the selection. */
public final class UIMultiReplayBar extends UIElement
{
    private final UIFilmPanel panel;
    private final UIElement bar = new UIElement();
    private final UILabel count = new UILabel(IKey.EMPTY);
    private final UIButton mode;
    private int lastCount = -1;

    public UIMultiReplayBar(UIFilmPreview preview)
    {
        this.panel = preview.getFilmPanel();
        this.full(preview);
        this.mode = new UIButton(IKey.raw("Relative"), button -> ReplayMultiEdit.relative.set(!ReplayMultiEdit.relative.get()));
        this.mode.tooltip(IKey.raw("Relative: preserve each replay's differences. Absolute: set changed components to the active replay's value."));
        UIButton process = new UIButton(IKey.raw("Selection tools…"), button -> this.getContext().replaceContextMenu(
            this.panel.replayEditor.replaysList.replays.createContextMenu(this.getContext())));
        process.tooltip(IKey.raw("Process selected: randomize, offset or arrange the selected replays."));
        this.count.w(88);
        this.mode.w(68);
        process.w(110);
        this.bar.relative(this).x(64).y(1F, -12).w(274).h(20).anchor(0F, 1F).row(4).height(20);
        this.bar.add(this.count, this.mode, process);
        this.add(this.bar);
    }

    @Override
    public void render(UIContext context)
    {
        int size = this.panel.replayEditor.replaysList.replays.getSelectedReplays().size();
        this.bar.setVisible(size > 1 && ReplayMultiEdit.enabled != null && ReplayMultiEdit.enabled.get());
        if (size != this.lastCount)
        {
            this.lastCount = size;
            this.count.label = IKey.raw(size + " replays");
        }
        this.mode.label = IKey.raw(ReplayMultiEdit.relative != null && ReplayMultiEdit.relative.get() ? "Relative" : "Absolute");
        super.render(context);
    }
}
