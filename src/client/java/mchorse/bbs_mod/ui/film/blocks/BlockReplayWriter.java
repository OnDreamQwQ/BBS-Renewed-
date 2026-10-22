package mchorse.bbs_mod.ui.film.blocks;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.film.replays.ReplayScaleKeyframes;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.utils.interps.Interpolations;
import mchorse.bbs_mod.utils.keyframes.KeyframeChannel;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Writes ordinary, editable BBS curves; playback never depends on wall-clock time. */
public final class BlockReplayWriter
{
    public record Animation(int preset, int order, int delay, int duration, int hold, double distance) {}

    private BlockReplayWriter() {}

    public static int create(UIFilmPanel panel, BlockSelection selection, Animation animation, boolean replace)
    {
        if (selection.size() == 0) throw new IllegalArgumentException("Select some blocks first.");
        var world = Minecraft.getInstance().level;
        for (var entry : selection.blocks().entrySet())
        {
            if (entry.getValue().hasBlockEntity())
                throw new IllegalArgumentException("Block entities cannot become block replays. Export the selection as NBT instead.");
            if (entry.getValue().getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL)
                throw new IllegalArgumentException("This selection contains a fluid or a block without a model. Use NBT export instead.");
            if (!world.hasChunkAt(entry.getKey()) || !world.getBlockState(entry.getKey()).equals(entry.getValue()))
                throw new IllegalArgumentException("World blocks changed. Clear the selection and select them again.");
        }
        var replays = panel.getData().replays;
        List<Replay> captured = new ArrayList<>();
        String category = "Blocks " + UUID.randomUUID().toString().substring(0, 8);
        int cursor = panel.getCursor();
        int index = 0;
        for (BlockPos pos : selection.ordered(animation.order()))
        {
            Replay replay = new Replay("");
            replay.uuid.set(UUID.randomUUID().toString());
            replay.category.set(category);
            replay.label.set("Block " + (++index) + " [" + pos.getX() + ", " + pos.getY() + ", " + pos.getZ() + "]");
            replay.shadow.set(false);
            BlockForm form = new BlockForm();
            form.blockState.set(selection.blocks().get(pos));
            replay.form.set(form);
            replay.keyframes.x.insert(0, pos.getX() + 0.5D);
            replay.keyframes.y.insert(0, (double) pos.getY());
            replay.keyframes.z.insert(0, pos.getZ() + 0.5D);
            if (replace) replay.sourceBlocks.set(BlockSourceMask.encode(pos));
            animate(replay, animation, cursor + (index - 1) * animation.delay(), (selection.size() - 1) * animation.delay());
            captured.add(replay);
        }
        fence(panel);
        replays.preNotify(IValueListener.FLAG_UNMERGEABLE);
        for (Replay replay : captured) replays.add(replay);
        replays.sync();
        replays.postNotify(IValueListener.FLAG_UNMERGEABLE);
        fence(panel);
        panel.getController().createEntities();
        panel.replayEditor.replaysList.replays.refreshReplayList();
        panel.replayEditor.setReplay(captured.get(0));
        BlockSourceMask.update(panel.getController().editorController);
        return captured.size();
    }

    private static void animate(Replay replay, Animation animation, int start, int staggerSpan)
    {
        int end = start + animation.duration();
        int back = end + staggerSpan + animation.hold();
        ReplayScaleKeyframes scale = (ReplayScaleKeyframes) replay.keyframes;
        switch (animation.preset())
        {
            case 1, 2 ->
            {
                boolean appear = animation.preset() == 2;
                for (var channel : List.of(scale.scaleX, scale.scaleY, scale.scaleZ))
                {
                    key(channel, 0, appear ? 0D : 1D);
                    key(channel, start, appear ? 0D : 1D);
                    key(channel, end, appear ? 1D : 0D);
                    if (!appear)
                    {
                        key(channel, back, 0D);
                        key(channel, back + animation.duration(), 1D);
                    }
                }
            }
            case 3, 4 ->
            {
                double origin = replay.keyframes.y.interpolate(0, 0D);
                double offset = (animation.preset() == 3 ? -1 : 1) * animation.distance();
                key(replay.keyframes.y, start, origin);
                key(replay.keyframes.y, end, origin + offset);
                key(replay.keyframes.y, back, origin + offset);
                key(replay.keyframes.y, back + animation.duration(), origin);
            }
            default -> { }
        }
    }

    private static void key(KeyframeChannel<Double> channel, int tick, double value)
    {
        int index = channel.insert(tick, value);
        channel.getKeyframes().get(index).getInterpolation().setInterp(Interpolations.LINEAR);
    }

    static void fence(UIFilmPanel panel)
    {
        if (panel.getUndoHandler() == null) return;
        panel.getUndoHandler().submitUndo();
        panel.getUndoHandler().getUndoManager().markLastUndoNoMerging();
    }
}
