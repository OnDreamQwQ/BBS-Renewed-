package mchorse.bbs_mod.camera.clips.misc;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityFluidInteraction;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;

/** Only the native water-eye flag changes during HUD extraction; physics never ticks here. */
final class TrackedWaterEyes implements AutoCloseable
{
    private final List<Object> trackers;
    private final List<Object> original;
    private final List<Boolean> eyes = new ArrayList<>();
    private final Field inside;

    @SuppressWarnings("unchecked")
    TrackedWaterEyes(Entity entity, boolean submerged) throws ReflectiveOperationException
    {
        Field interaction = field(Entity.class, "fluidInteraction");
        Object fluids = interaction.get(entity);
        this.trackers = (List<Object>) field(EntityFluidInteraction.class, "fluidTrackers").get(fluids);
        this.original = new ArrayList<>(this.trackers);
        Class<?> tracker = Class.forName("net.minecraft.world.entity.EntityFluidInteraction$Tracker");
        this.inside = field(tracker, "eyesInside");
        Field type = field(tracker, "fluidType");
        for (Object entry : this.original) this.eyes.add(this.inside.getBoolean(entry));
        try
        {
            Method create = EntityFluidInteraction.class.getDeclaredMethod("getOrCreateTrackerFor", Holder.class);
            create.setAccessible(true);
            Object water = create.invoke(fluids, BuiltInRegistries.FLUID.wrapAsHolder(Fluids.WATER));
            for (Object entry : this.trackers)
                if (((Holder<Fluid>) type.get(entry)).is(FluidTags.WATER)) this.inside.setBoolean(entry, submerged);
            this.inside.setBoolean(water, submerged);
        }
        catch (ReflectiveOperationException | RuntimeException error)
        {
            this.close();
            throw error;
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException
    {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Override
    public void close() throws IllegalAccessException
    {
        this.trackers.clear();
        this.trackers.addAll(this.original);
        for (int i = 0; i < this.original.size(); i++) this.inside.setBoolean(this.original.get(i), this.eyes.get(i));
    }
}
