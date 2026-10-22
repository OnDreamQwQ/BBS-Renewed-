package mchorse.bbs_mod.ui.film.blocks;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.categories.UserFormCategory;
import mchorse.bbs_mod.forms.forms.AnchorForm;
import mchorse.bbs_mod.forms.forms.BlockForm;
import mchorse.bbs_mod.forms.forms.BodyPart;
import mchorse.bbs_mod.l10n.keys.IKey;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.level.block.state.BlockState;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Vanilla structure NBT, plus a reusable BBS form without a StructureForm dependency. */
public final class BlockStructureExport
{
    private BlockStructureExport() {}

    public static Path nbt(BlockSelection selection) throws IOException
    {
        if (selection.size() == 0) throw new IllegalArgumentException("Select some blocks first.");
        BlockPos min = minimum(selection);
        int maxX = min.getX(), maxY = min.getY(), maxZ = min.getZ();
        List<BlockState> states = new ArrayList<>();
        ListTag blocks = new ListTag();
        var world = Minecraft.getInstance().level;
        var entityTags = entityTags(selection);
        for (var entry : selection.blocks().entrySet())
        {
            BlockPos pos = entry.getKey();
            if (!world.hasChunkAt(pos) || !world.getBlockState(pos).equals(entry.getValue()))
                throw new IllegalArgumentException("World blocks changed. Select them again before exporting.");
            maxX = Math.max(maxX, pos.getX()); maxY = Math.max(maxY, pos.getY()); maxZ = Math.max(maxZ, pos.getZ());
            int state = states.indexOf(entry.getValue());
            if (state < 0) { state = states.size(); states.add(entry.getValue()); }
            CompoundTag block = new CompoundTag();
            block.put("pos", ints(pos.getX() - min.getX(), pos.getY() - min.getY(), pos.getZ() - min.getZ()));
            block.putInt("state", state);
            if (entityTags.containsKey(pos)) block.put("nbt", entityTags.get(pos));
            blocks.add(block);
        }
        CompoundTag root = new CompoundTag();
        root.putInt("DataVersion", SharedConstants.getCurrentVersion().dataVersion().version());
        root.put("size", ints(maxX - min.getX() + 1, maxY - min.getY() + 1, maxZ - min.getZ() + 1));
        ListTag palette = new ListTag();
        states.forEach(state -> palette.add(NbtUtils.writeBlockState(state)));
        root.put("palette", palette);
        root.put("blocks", blocks);
        root.put("entities", new ListTag());
        Path directory = BBSMod.getAssetsPath("structures").toPath();
        Files.createDirectories(directory);
        Path file = directory.resolve("blocks_" + java.util.UUID.randomUUID().toString().substring(0, 8) + ".nbt");
        NbtIo.writeCompressed(root, file);
        return file;
    }

    private static java.util.Map<BlockPos, CompoundTag> entityTags(BlockSelection selection) throws IOException
    {
        if (selection.blocks().values().stream().noneMatch(BlockState::hasBlockEntity)) return java.util.Map.of();
        var mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null) throw new IOException("Block entity NBT export requires a single-player world; the client does not know container contents.");
        var dimension = mc.level.dimension();
        var selected = new java.util.LinkedHashMap<>(selection.blocks());
        try
        {
            return server.submit(() ->
            {
                var level = server.getLevel(dimension);
                if (level == null) throw new IllegalStateException("The selected world is no longer loaded.");
                java.util.Map<BlockPos, CompoundTag> tags = new java.util.HashMap<>();
                for (var entry : selected.entrySet())
                {
                    if (!level.getBlockState(entry.getKey()).equals(entry.getValue()))
                        throw new IllegalStateException("World blocks changed. Select them again before exporting.");
                    var entity = level.getBlockEntity(entry.getKey());
                    if (entity != null) tags.put(entry.getKey(), entity.saveWithFullMetadata(level.registryAccess()));
                }
                return tags;
            }).get(3, java.util.concurrent.TimeUnit.SECONDS);
        }
        catch (Exception exception)
        {
            throw new IOException("Could not capture server block data: " + exception.getMessage(), exception);
        }
    }

    public static AnchorForm form(BlockSelection selection)
    {
        if (selection.size() == 0) throw new IllegalArgumentException("Select some blocks first.");
        AnchorForm group = new AnchorForm();
        group.name.set("Captured structure (" + selection.size() + " blocks)");
        BlockPos min = minimum(selection);
        for (var entry : selection.blocks().entrySet())
        {
            if (entry.getValue().hasBlockEntity())
                throw new IllegalArgumentException("Block entities require NBT export; BBS Block forms do not store their contents.");
            if (entry.getValue().getRenderShape() != net.minecraft.world.level.block.RenderShape.MODEL)
                throw new IllegalArgumentException("Fluids and blocks without a model require NBT export.");
            BlockForm block = new BlockForm();
            block.blockState.set(entry.getValue());
            BodyPart part = new BodyPart("");
            part.setForm(block);
            part.transform.get().translate.set(entry.getKey().getX() - min.getX(),
                entry.getKey().getY() - min.getY(), entry.getKey().getZ() - min.getZ());
            group.parts.addBodyPart(part);
        }
        var section = BBSModClient.getFormCategories().getUserForms();
        UserFormCategory category = null;
        for (var candidate : section.categories)
            if (candidate.getProcessedTitle().equals("Captured blocks")) category = candidate;
        if (category == null)
        {
            category = new UserFormCategory(IKey.raw("Captured blocks"),
                BBSModClient.getFormCategories().visibility.get(java.util.UUID.randomUUID().toString()), section);
            section.addUserCategory(category);
        }
        category.addForm(group);
        BBSModClient.getFormCategories().markDirty();
        return group;
    }

    static BlockPos minimum(BlockSelection selection)
    {
        return new BlockPos(selection.blocks().keySet().stream().mapToInt(BlockPos::getX).min().orElseThrow(),
            selection.blocks().keySet().stream().mapToInt(BlockPos::getY).min().orElseThrow(),
            selection.blocks().keySet().stream().mapToInt(BlockPos::getZ).min().orElseThrow());
    }

    private static ListTag ints(int x, int y, int z)
    {
        ListTag list = new ListTag();
        list.add(IntTag.valueOf(x)); list.add(IntTag.valueOf(y)); list.add(IntTag.valueOf(z));
        return list;
    }
}
