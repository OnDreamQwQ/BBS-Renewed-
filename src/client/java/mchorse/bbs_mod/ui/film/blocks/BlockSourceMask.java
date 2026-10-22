package mchorse.bbs_mod.ui.film.blocks;

import mchorse.bbs_mod.film.BaseFilmController;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Only the client's chunk cache changes. Nothing is sent to or saved by the server. */
public final class BlockSourceMask
{
    private static final Map<BaseFilmController, Set<BlockPos>> owners = new IdentityHashMap<>();
    private static final Map<BlockPos, BlockState> hidden = new HashMap<>();
    private static ClientLevel world;
    private static boolean internalChange;

    private BlockSourceMask() {}

    public static String encode(BlockPos pos)
    {
        return Minecraft.getInstance().level.dimension().identifier() + "|" + pos.getX() + "|" + pos.getY() + "|" + pos.getZ();
    }

    public static void update(BaseFilmController controller)
    {
        tickWorld(Minecraft.getInstance().level);
        if (world == null || controller.film == null) return;
        Set<BlockPos> positions = new HashSet<>();
        String dimension = world.dimension().identifier().toString();
        for (var replay : controller.film.replays.getList())
        {
            if (!replay.enabled.get() || replay.relative.get()) continue;
            String source = replay.sourceBlocks.get();
            if (source.isEmpty()) continue;
            for (String line : source.split("\n"))
            {
                String[] fields = line.split("\\|");
                if (fields.length != 4 || !fields[0].equals(dimension)) continue;
                try
                {
                    positions.add(new BlockPos(Integer.parseInt(fields[1]), Integer.parseInt(fields[2]), Integer.parseInt(fields[3])));
                }
                catch (NumberFormatException exception)
                {
                    org.slf4j.LoggerFactory.getLogger("bbs/block_tools").warn("Invalid captured block coordinate: {}", line);
                }
            }
        }
        owners.put(controller, positions);
        apply();
    }

    public static void remove(BaseFilmController controller)
    {
        owners.remove(controller);
        apply();
    }

    public static void tick(ClientLevel current)
    {
        tickWorld(current);
        owners.keySet().removeIf(controller ->
        {
            if (controller instanceof mchorse.bbs_mod.ui.film.controller.FilmEditorController editor)
                return editor.controller.editorController != editor
                    || !(mchorse.bbs_mod.ui.framework.UIScreen.getCurrentMenu() instanceof mchorse.bbs_mod.ui.dashboard.UIDashboard dashboard)
                    || dashboard.panels.panel != editor.controller.panel;
            return !mchorse.bbs_mod.BBSModClient.getFilms().getControllers().contains(controller);
        });
        apply();
    }

    /** Called by the existing client block-update hook; retain changes arriving from the server. */
    public static boolean changed(ClientLevel changedWorld, BlockPos pos)
    {
        if (internalChange) return true;
        if (world == changedWorld && hidden.containsKey(pos)) hidden.put(pos.immutable(), world.getBlockState(pos));
        return false;
    }

    private static void set(BlockPos pos, BlockState state)
    {
        internalChange = true;
        try { world.setBlock(pos, state, 18); }
        finally { internalChange = false; }
    }

    private static void tickWorld(ClientLevel current)
    {
        if (world == current) return;
        /* Old chunks belong to a discarded level; restoring them would touch the wrong world. */
        hidden.clear();
        owners.clear();
        world = current;
    }

    private static void apply()
    {
        if (world == null) return;
        Set<BlockPos> wanted = new HashSet<>();
        if (BlockTools.enabled != null && BlockTools.enabled.get())
            for (Set<BlockPos> positions : owners.values()) wanted.addAll(positions);
        var iterator = hidden.entrySet().iterator();
        while (iterator.hasNext())
        {
            var entry = iterator.next();
            if (!world.hasChunkAt(entry.getKey())) { iterator.remove(); continue; }
            if (wanted.contains(entry.getKey())) continue;
            if (world.getBlockState(entry.getKey()).isAir()) set(entry.getKey(), entry.getValue());
            iterator.remove();
        }
        for (BlockPos pos : wanted)
        {
            if (!world.hasChunkAt(pos)) continue;
            BlockState state = world.getBlockState(pos);
            /* Block entities need their own render/NBT capture, so never discard one here. */
            if (state.hasBlockEntity()) { hidden.remove(pos); continue; }
            if (state.isAir()) continue;
            hidden.put(pos, state);
            set(pos, Blocks.AIR.defaultBlockState());
        }
    }
}
