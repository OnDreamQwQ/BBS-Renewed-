package mchorse.bbs_mod.ui.film.blocks;

import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIToggle;
import mchorse.bbs_mod.ui.framework.elements.input.UITrackpad;
import mchorse.bbs_mod.ui.framework.elements.utils.UIText;
import mchorse.bbs_mod.ui.utils.UI;

final class UIBlockSelectionControls extends UIElement
{
    final UIText status = new UIText();
    int mode, preset = 1, order;
    int radius, delay = 2, duration = 10, hold = 20;
    double distance = 4;
    boolean replace = true;
    private final UIBlockSelection tool;
    private final String[] presets = {"No animation", "Disappear + return", "Appear", "Fall + return", "Rise + return"};
    private final String[] orders = {"Paint order", "Reverse paint order", "Bottom to top", "Random (stable)"};

    UIBlockSelectionControls(UIBlockSelection tool)
    {
        this.tool = tool;
        this.column(4).vertical().stretch().padding(7);
        UIButton mode = new UIButton(IKey.raw("Mode: Paint"), button ->
        {
            this.tool.cancelStroke();
            this.mode = 1 - this.mode;
            button.label = IKey.raw("Mode: " + (this.mode == 0 ? "Paint" : "Box"));
        });
        UIButton preset = new UIButton(IKey.raw(this.presets[this.preset]), button ->
        {
            this.preset = (this.preset + 1) % this.presets.length;
            button.label = IKey.raw(this.presets[this.preset]);
        });
        UIButton order = new UIButton(IKey.raw(this.orders[this.order]), button ->
        {
            this.order = (this.order + 1) % this.orders.length;
            button.label = IKey.raw(this.orders[this.order]);
        });
        UIToggle replace = new UIToggle(IKey.raw("Replace source in film view"), true, button -> this.replace = button.getValue());
        replace.tooltip(IKey.raw("Temporarily hide original blocks on this client. Closing the film restores them. The server world is unchanged."));
        this.add(new UIText("WORLD BLOCKS"), this.status,
            new UIText("Left-drag: select · Shift: erase\nBox: drag between two corners"), mode,
            new UIText("Brush radius (blocks)"), number(0, 0, 8, value -> this.radius = value),
            UI.row(4, button("Undo stroke", tool.selection::undo), button("Clear", tool.selection::clear)),
            new UIText("Animation at the playhead"), preset, order,
            new UIText("Delay per block (ticks)"), number(this.delay, 0, 200, value -> this.delay = value),
            new UIText("Duration (ticks)"), number(this.duration, 1, 1200, value -> this.duration = value),
            new UIText("Hold before return (ticks)"), number(this.hold, 1, 1200, value -> this.hold = value),
            new UIText("Travel distance (blocks)"), number(4, 1, 128, value -> this.distance = value), replace,
            button("Create individual replays", this::capture),
            button("Save as BBS structure form", () -> this.run(() ->
            {
                BlockStructureExport.form(tool.selection);
                return "Saved in Forms > Captured blocks.";
            })),
            button("Export vanilla structure (.nbt)", () -> this.run(() -> "Saved structures/" + BlockStructureExport.nbt(tool.selection).getFileName())),
            button("Close selection tool", tool::toggle));
    }

    private UITrackpad number(int initial, int min, int max, java.util.function.IntConsumer callback)
    {
        UITrackpad field = new UITrackpad(value -> callback.accept(value.intValue())).limit(min, max).integer();
        field.setValue(initial);
        return field;
    }

    private UIButton button(String title, Runnable action)
    {
        return new UIButton(IKey.raw(title), button -> action.run());
    }

    private void capture()
    {
        this.run(() ->
        {
            int count = BlockReplayWriter.create(this.tool.panel, this.tool.selection,
                new BlockReplayWriter.Animation(this.preset, this.order, this.delay, this.duration, this.hold, this.distance), this.replace);
            int end = this.tool.panel.getCursor() + (count - 1) * this.delay + this.duration;
            if (this.preset == 0) end = this.tool.panel.getCursor();
            if (this.preset == 1 || this.preset == 3 || this.preset == 4)
                end += (count - 1) * this.delay + this.hold + this.duration;
            this.tool.selection.clear();
            return "Created " + count + " editable block replays; animation ends at tick " + end
                + (this.tool.panel.getData().camera.calculateDuration() < end ? ". Extend the camera timeline to play the full animation." : ".")
                + " Ctrl+Z outside selection mode undoes the batch.";
        });
    }

    private void run(Operation operation)
    {
        try { this.tool.selection.message = operation.run(); }
        catch (Exception exception)
        {
            this.tool.selection.message = exception.getMessage() == null ? exception.toString() : exception.getMessage();
            org.slf4j.LoggerFactory.getLogger("bbs/block_tools").warn("Block operation failed", exception);
        }
    }

    private interface Operation { String run() throws Exception; }
}
