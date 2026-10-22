package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import java.lang.reflect.Field;

/** Mirror native item-use inputs only during extraction; never start an actual gameplay action. */
public final class TrackedItemUseScope implements AutoCloseable
{
    private static final Field ITEM = field("useItem"), REMAINING = field("useItemRemaining");
    private static EntityDataAccessor<Byte> accessor()
    {
        try { return (EntityDataAccessor<Byte>) field("DATA_LIVING_ENTITY_FLAGS").get(null); }
        catch (IllegalAccessException error) { throw new IllegalStateException(error); }
    }
    private final LivingEntity player;
    private final SynchedEntityData.DataItem<Byte> flags;
    private final byte originalFlags;
    private final ItemStack originalItem;
    private final int originalRemaining;
    private final Boolean originalStarted;
    private final Object originalHand;
    private boolean closed;

    public TrackedItemUseScope(LivingEntity player, IEntity source)
    {
        this.player = player;
        flags = dataItem(player);
        originalFlags = flags.getValue();
        try
        {
            originalItem = (ItemStack) ITEM.get(player);
            originalRemaining = REMAINING.getInt(player);
            originalStarted = player instanceof net.minecraft.client.player.LocalPlayer ? localField("startedUsingItem").getBoolean(player) : null;
            originalHand = player instanceof net.minecraft.client.player.LocalPlayer ? localField("usingItemHand").get(player) : null;
        }
        catch (IllegalAccessException error) { throw new IllegalStateException("Cannot capture native item use", error); }
        try
        {
            boolean offhand = source.getActiveHand() == InteractionHand.OFF_HAND;
            byte next = (byte) ((originalFlags & ~3) | (source.isUsingItem() ? 1 : 0) | (offhand ? 2 : 0));
            // Render input only: do not notify gameplay callbacks or mark network data dirty.
            flags.setValue(next);
            if (originalStarted != null)
            {
                localField("startedUsingItem").setBoolean(player, source.isUsingItem());
                localField("usingItemHand").set(player, source.getActiveHand());
            }
            ITEM.set(player, source.isUsingItem() ? player.getItemInHand(source.getActiveHand()).copy() : ItemStack.EMPTY);
            int remaining = source.getItemUseTimeLeft();
            // Replay stubs store elapsed use ticks; MCEntity exposes native remaining ticks.
            if (!(source instanceof mchorse.bbs_mod.forms.entities.MCEntity))
                remaining = Math.max(0, player.getUseItem().getUseDuration(player) - remaining);
            REMAINING.setInt(player, source.isUsingItem() ? remaining : 0);
        }
        catch (Throwable error)
        {
            try { close(); } catch (Throwable restore) { error.addSuppressed(restore); }
            throw new IllegalStateException("Cannot prepare native item use", error);
        }
    }

    private static Field field(String name)
    {
        try { Field field = LivingEntity.class.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Native item-use fields changed", error); }
    }

    private static Field localField(String name)
    {
        try { Field field = net.minecraft.client.player.LocalPlayer.class.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Native local item-use fields changed", error); }
    }

    private static SynchedEntityData.DataItem<Byte> dataItem(LivingEntity player)
    {
        try
        {
            var method = SynchedEntityData.class.getDeclaredMethod("getItem", EntityDataAccessor.class);
            method.setAccessible(true);
            return (SynchedEntityData.DataItem<Byte>) method.invoke(player.getEntityData(), accessor());
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot read native item-use flags", error); }
    }

    @Override public void close()
    {
        if (closed) return;
        try
        {
            flags.setValue(originalFlags);
            ITEM.set(player, originalItem);
            REMAINING.setInt(player, originalRemaining);
            if (originalStarted != null)
            {
                localField("startedUsingItem").setBoolean(player, originalStarted);
                localField("usingItemHand").set(player, originalHand);
            }
            closed = true;
        }
        catch (IllegalAccessException error) { throw new IllegalStateException("Cannot restore native item use", error); }
    }
}
