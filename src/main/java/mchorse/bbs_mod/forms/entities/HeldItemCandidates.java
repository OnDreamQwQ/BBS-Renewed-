package mchorse.bbs_mod.forms.entities;

import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;

import java.lang.ref.ReferenceQueue;
import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.Map;

/** Weak identity membership: empty hands need no whole-scene lighting scan. */
public final class HeldItemCandidates
{
    private static final ReferenceQueue<StubEntity> queue = new ReferenceQueue<>();
    private static final Map<Key, Boolean> candidates = new HashMap<>();
    private static volatile boolean mayHaveItems;

    private HeldItemCandidates() {}

    static void register(StubEntity entity)
    {
        /* Subclasses may supply equipment without using the base setter. */
        if (entity.getClass() != StubEntity.class) mark(entity, true);
    }

    static void changed(StubEntity entity, EquipmentSlot slot, ItemStack stack)
    {
        if (slot != EquipmentSlot.MAINHAND && slot != EquipmentSlot.OFFHAND) return;
        if (stack == ItemStack.EMPTY && !mayHaveItems && entity.getClass() == StubEntity.class) return;
        observe(entity);
    }

    public static void observe(StubEntity entity)
    {
        /* Noncanonical empty stacks can be refilled in place without another setter. */
        mark(entity, entity.getClass() != StubEntity.class
            || entity.getEquipmentStack(EquipmentSlot.MAINHAND) != ItemStack.EMPTY
            || entity.getEquipmentStack(EquipmentSlot.OFFHAND) != ItemStack.EMPTY);
    }

    private static synchronized void mark(StubEntity entity, boolean present)
    {
        drain();
        if (present)
        {
            if (!candidates.containsKey(new Key(entity, null))) candidates.put(new Key(entity, queue), true);
        }
        else if (mayHaveItems) candidates.remove(new Key(entity, null));
        mayHaveItems = !candidates.isEmpty();
    }

    public static synchronized boolean any()
    {
        drain();
        return mayHaveItems;
    }

    private static void drain()
    {
        for (var ref = queue.poll(); ref != null; ref = queue.poll()) candidates.remove(ref);
        mayHaveItems = !candidates.isEmpty();
    }

    private static final class Key extends WeakReference<StubEntity>
    {
        private final int hash;
        Key(StubEntity entity, ReferenceQueue<StubEntity> queue)
        {
            super(entity, queue);
            this.hash = System.identityHashCode(entity);
        }
        @Override public int hashCode() { return this.hash; }
        @Override public boolean equals(Object other)
        {
            return this == other || other instanceof Key key && this.get() != null && this.get() == key.get();
        }
    }
}
