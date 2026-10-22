package mchorse.bbs_mod.compat.lambdynlights;

import dev.lambdaurora.lambdynlights.api.DynamicLightsContext;
import dev.lambdaurora.lambdynlights.api.DynamicLightsInitializer;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.entities.IEntity;
import mchorse.bbs_mod.forms.entities.StubEntity;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIScreen;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/** Loaded only by LambDynamicLights' optional API entrypoint. */
public final class ReplayDynamicLights implements DynamicLightsInitializer
{
    private static boolean registered;
    private final Map<IEntity, ReplayItemLight> lights = new IdentityHashMap<>();
    private DynamicLightsContext context;
    private ClientLevel world;
    private ValueBoolean enabled;
    private boolean presenceReady;

    @Override
    public void onInitializeDynamicLights(DynamicLightsContext context)
    {
        if (registered) return;
        registered = true;
        this.context = context;
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft client)
    {
        if (this.enabled == null)
        {
            BBSMod.setupConfig(Icons.SETTINGS, "replay_lights", BBSMod.getSettingsPath("replay_lights.json"), builder ->
            {
                builder.category("general");
                this.enabled = builder.getBoolean("enabled", true);
            });
        }

        if (client.level != this.world)
        {
            this.clear();
            this.world = client.level;
            this.presenceReady = false;
        }
        if (this.world == null || !this.enabled.get())
        {
            this.clear();
            return;
        }

        if (this.presenceReady && !mchorse.bbs_mod.forms.entities.HeldItemCandidates.any())
        {
            this.clear();
            return;
        }

        Set<IEntity> alive = Collections.newSetFromMap(new IdentityHashMap<>());
        Set<IEntity> entities = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var controller : BBSModClient.getFilms().getControllers()) entities.addAll(controller.getEntities().values());
        if (UIScreen.getCurrentMenu() instanceof UIDashboard dashboard
            && dashboard.panels.panel instanceof UIFilmPanel panel)
        {
            entities.addAll(panel.getController().getEntities().values());
        }
        if (!this.presenceReady)
        {
            for (IEntity entity : entities) if (entity instanceof StubEntity stub) mchorse.bbs_mod.forms.entities.HeldItemCandidates.observe(stub);
            this.presenceReady = true;
        }
        for (IEntity entity : entities)
        {
            if (!(entity instanceof StubEntity) || entity.getWorld() != this.world
                || entity.getForm() == null || !entity.getForm().visible.get()) continue;
            var main = entity.getEquipmentStack(EquipmentSlot.MAINHAND);
            var off = entity.getEquipmentStack(EquipmentSlot.OFFHAND);
            if (main.isEmpty() && off.isEmpty()) continue;
            double x = entity.getX();
            double y = entity.getY() + entity.getEyeHeight();
            double z = entity.getZ();
            boolean submerged = this.world.getFluidState(BlockPos.containing(x, y, z)).is(FluidTags.WATER);
            int luminance = Math.max(
                this.context.itemLightSourceManager().getLuminance(main, submerged),
                this.context.itemLightSourceManager().getLuminance(off, submerged));
            if (luminance == 0) continue;
            alive.add(entity);
            ReplayItemLight light = this.lights.get(entity);
            if (light == null)
            {
                light = new ReplayItemLight(x, y, z, luminance);
                this.lights.put(entity, light);
                this.context.dynamicLightBehaviorManager().add(light);
            }
            else light.update(x, y, z, luminance);
        }
        this.lights.entrySet().removeIf(entry ->
        {
            if (alive.contains(entry.getKey())) return false;
            this.context.dynamicLightBehaviorManager().remove(entry.getValue());
            return true;
        });
    }

    private void clear()
    {
        for (ReplayItemLight light : this.lights.values()) this.context.dynamicLightBehaviorManager().remove(light);
        this.lights.clear();
    }
}
