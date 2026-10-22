package mchorse.bbs_mod.actions;

import mchorse.bbs_mod.BBSMod;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;

/** Native replay effects may hit actors, but never the human operating the film editor. */
public final class EditorObserverProtection
{
    private static boolean registered;

    private EditorObserverProtection() {}

    public static synchronized void register()
    {
        if (registered) return;
        ServerLivingEntityEvents.ALLOW_DAMAGE.register(EditorObserverProtection::allowDamage);
        registered = true;
    }

    private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount)
    {
        return !BBSMod.getActions().isEditorObserver(entity);
    }
}
