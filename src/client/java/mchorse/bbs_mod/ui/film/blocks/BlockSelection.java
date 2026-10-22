package mchorse.bbs_mod.ui.film.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Insertion order is also the animation's paint order. One undo entry per stroke. */
public final class BlockSelection
{
    public static final int LIMIT = 2048;
    private final LinkedHashMap<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    private final ArrayDeque<Map<BlockPos, BlockState>> undo = new ArrayDeque<>();
    private final ArrayDeque<Map<BlockPos, BlockState>> redo = new ArrayDeque<>();
    private Map<BlockPos, BlockState> before;
    public String message = "";

    public Map<BlockPos, BlockState> blocks() { return java.util.Collections.unmodifiableMap(this.blocks); }
    public int size() { return this.blocks.size(); }

    public void begin()
    {
        if (this.before == null) this.before = new LinkedHashMap<>(this.blocks);
        this.message = "";
    }

    public void finish()
    {
        if (this.before != null && !this.before.equals(this.blocks))
        {
            this.undo.push(this.before);
            this.redo.clear();
            while (this.undo.size() > 32) this.undo.removeLast();
        }
        this.before = null;
    }

    public void cancel()
    {
        if (this.before != null)
        {
            this.blocks.clear();
            this.blocks.putAll(this.before);
        }
        this.before = null;
    }

    public void undo()
    {
        this.cancel();
        if (this.undo.isEmpty()) return;
        this.redo.push(new LinkedHashMap<>(this.blocks));
        this.blocks.clear();
        this.blocks.putAll(this.undo.pop());
    }

    public void redo()
    {
        this.cancel();
        if (this.redo.isEmpty()) return;
        this.undo.push(new LinkedHashMap<>(this.blocks));
        this.blocks.clear();
        this.blocks.putAll(this.redo.pop());
    }

    public void clear()
    {
        this.begin();
        this.blocks.clear();
        this.finish();
    }

    public void reset()
    {
        this.blocks.clear();
        this.undo.clear();
        this.redo.clear();
        this.before = null;
        this.message = "";
    }

    public void brush(Level level, BlockPos center, Direction face, int radius, boolean subtract)
    {
        for (int a = -radius; a <= radius; a++)
            for (int b = -radius; b <= radius; b++)
            {
                BlockPos pos = switch (face.getAxis())
                {
                    case X -> center.offset(0, a, b);
                    case Y -> center.offset(a, 0, b);
                    case Z -> center.offset(a, b, 0);
                };
                this.put(level, pos, subtract);
            }
    }

    public void box(Level level, BlockPos first, BlockPos last, boolean subtract)
    {
        long volume = (Math.abs((long) first.getX() - last.getX()) + 1)
            * (Math.abs((long) first.getY() - last.getY()) + 1)
            * (Math.abs((long) first.getZ() - last.getZ()) + 1);
        if (volume > 65536)
        {
            this.message = "Box too large (maximum 65,536 cells).";
            return;
        }
        for (BlockPos pos : BlockPos.betweenClosed(first, last)) this.put(level, pos, subtract);
    }

    private void put(Level level, BlockPos pos, boolean subtract)
    {
        if (subtract) { this.blocks.remove(pos); return; }
        if (!level.hasChunkAt(pos)) { this.message = "Selection crosses unloaded chunks."; return; }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return;
        if (this.blocks.size() >= LIMIT && !this.blocks.containsKey(pos))
        {
            this.message = "Selection limit: " + LIMIT + " blocks.";
            return;
        }
        this.blocks.put(pos.immutable(), state);
    }

    public List<BlockPos> ordered(int order)
    {
        List<BlockPos> result = new ArrayList<>(this.blocks.keySet());
        if (order == 1) java.util.Collections.reverse(result);
        if (order == 2) result.sort(java.util.Comparator.comparingInt((BlockPos pos) -> pos.getY())
            .thenComparingInt(pos -> pos.getX()).thenComparingInt(pos -> pos.getZ()));
        if (order == 3) result.sort(java.util.Comparator.comparingLong(pos -> mix(pos.asLong())));
        return result;
    }

    private static long mix(long value)
    {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
