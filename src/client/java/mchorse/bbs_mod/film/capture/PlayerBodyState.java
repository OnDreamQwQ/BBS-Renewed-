package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.actions.types.PlayerActionState;
import mchorse.bbs_mod.forms.entities.EntityState;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Pose;
import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/** Native model extraction reads a disposable body, then receives the recorded visual state. */
public final class PlayerBodyState
{
    private static final Map<Entity, WeakReference<IEntity>> SOURCES = new WeakHashMap<>();
    private PlayerBodyState() {}

    public static void prepare(IEntity source, Entity body)
    {
        SOURCES.put(body, new WeakReference<>(source));
        if (body instanceof net.minecraft.world.entity.Avatar avatar) avatar.setMainArm(PlayerAppearance.mainArm(source, avatar.getMainArm()));
        body.setPose(PlayerActionState.pose(source, source.getEntityPose()));
    }

    public static EntityRenderState extract(Entity body, float delta)
    {
        var reference = SOURCES.get(body);
        IEntity source = reference == null ? null : reference.get();
        var dispatcher = net.minecraft.client.Minecraft.getInstance().getEntityRenderDispatcher();
        EntityRenderState state;
        if (source != null && body instanceof net.minecraft.world.entity.LivingEntity living)
        {
            try (var scope = new mchorse.bbs_mod.camera.clips.misc.TrackedItemUseScope(living, source))
            {
                state = dispatcher.extractEntity(body, delta);
            }
        }
        else state = dispatcher.extractEntity(body, delta);
        apply(body, state, delta);
        return state;
    }

    public static void apply(Entity body, EntityRenderState state, float delta)
    {
        var reference = SOURCES.get(body);
        IEntity source = reference == null ? null : reference.get();
        if (source == null) return;
        if (state instanceof LivingEntityRenderState living)
        {
            living.deathTime = source.getDeathTime() > 0 ? source.getDeathTime() + delta : 0F;
            living.hasRedOverlay = source.getHurtTimer() > 0 || source.getDeathTime() > 0;
        }
        if (state instanceof net.minecraft.client.renderer.entity.state.AvatarRenderState avatar) PlayerAppearance.applyBody(avatar, source, delta);
        var view = PlayerActionState.view(source, delta);
        if (view != null && state instanceof LivingEntityRenderState living)
        {
            living.pose = PlayerActionState.pose(source, living.pose);
            living.bedOrientation = living.pose == Pose.SLEEPING ? Direction.valueOf(view.clip().bedDirection.get()) : null;
            living.isAutoSpinAttack = living.pose == Pose.SPIN_ATTACK;
        }
        if (state instanceof net.minecraft.client.renderer.entity.state.HumanoidRenderState humanoid)
            humanoid.isPassenger = humanoid.pose == Pose.SITTING || (view == null || view.clip().pose.get().isEmpty())
                && source instanceof mchorse.bbs_mod.forms.entities.MCEntity wrapper && wrapper.getMcEntity().isPassenger();
        var swing = PlayerActionState.swing(source, delta);
        if (swing != null && state instanceof ArmedEntityRenderState armed)
        {
            armed.currentSwing = swing.description();
            armed.swingAnimation = swing.progress();
        }
    }
}
