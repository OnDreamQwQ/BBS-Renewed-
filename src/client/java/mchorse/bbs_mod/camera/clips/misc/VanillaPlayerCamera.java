package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.entity.ActorEntity;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.ai.attributes.Attributes;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Vanilla 26.3 alignment/collision/sleeping, evaluated without moving the real player. */
public final class VanillaPlayerCamera
{
    private static final Method ALIGN = method("alignWithEntity", float.class);
    private static final Field EYE = field("eyeHeight"), OLD_EYE = field("eyeHeightOld");
    private static VanillaPlayerCamera instance;
    private static int evaluating;
    private final ClientLevel level;
    private final Camera camera = new Camera();
    private final Proxy player;

    private VanillaPlayerCamera(ClientLevel level)
    {
        this.level = level;
        this.player = new Proxy(level);
        camera.setLevel(level);
        camera.setEntity(player);
        try
        {
            EYE.setFloat(camera, 1F);
            OLD_EYE.setFloat(camera, 1F);
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException(error); }
    }

    public static boolean isEvaluating() { return evaluating > 0; }

    public static float[] recordedDimensions()
    {
        return recordedDimensions(Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false));
    }

    public static float[] recordedDimensions(float delta)
    {
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.mainCamera();
        evaluating++;
        try
        {
            float eye = OLD_EYE.getFloat(camera) + (EYE.getFloat(camera) - OLD_EYE.getFloat(camera)) * delta;
            float fov = (float) method("calculateFov", float.class).invoke(camera, delta);
            float hud = (float) method("calculateHudFov", float.class).invoke(camera, delta);
            return new float[] {eye, fov, hud};
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot record Vanilla camera", error); }
        finally { evaluating--; }
    }

    public static Position sample(IEntity actor, float delta, CameraType mode, float eye,
                                  float distance, boolean sleeping, Direction bed)
    {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) throw new IllegalStateException("Player camera requires a level");
        if (!Float.isFinite(eye) || !Float.isFinite(distance) || distance < 0F)
            throw new IllegalArgumentException("Invalid recorded player camera dimensions");
        if (instance == null || instance.level != mc.level) instance = new VanillaPlayerCamera(mc.level);
        Proxy proxy = instance.player;
        proxy.setPos(actor.getX(), actor.getY() + eye - 1D, actor.getZ());
        proxy.xo = actor.getPrevX();
        proxy.yo = actor.getPrevY() + eye - 1D;
        proxy.zo = actor.getPrevZ();
        proxy.yRotO = proxy.yHeadRotO = actor.getPrevHeadYaw();
        proxy.setYRot(actor.getHeadYaw());
        proxy.setYHeadRot(actor.getHeadYaw());
        proxy.xRotO = actor.getPrevPitch();
        proxy.setXRot(actor.getPitch());
        proxy.getAttribute(Attributes.CAMERA_DISTANCE).setBaseValue(distance);
        proxy.sleeping = sleeping;
        proxy.bed = bed;
        CameraType previous = mc.options.getCameraType();
        evaluating++;
        try
        {
            mc.options.setCameraType(mode);
            ALIGN.invoke(instance.camera, delta);
            var point = instance.camera.position();
            Position result = new Position();
            result.point.set(point.x, point.y, point.z);
            result.angle.yaw = instance.camera.yRot() + 180F;
            result.angle.pitch = instance.camera.xRot();
            return result;
        }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Cannot evaluate Vanilla player camera", error); }
        finally
        {
            mc.options.setCameraType(previous);
            evaluating--;
        }
    }

    private static Method method(String name, Class<?>... parameters)
    {
        try { Method method = Camera.class.getDeclaredMethod(name, parameters); method.setAccessible(true); return method; }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Minecraft camera changed: " + name, error); }
    }

    private static Field field(String name)
    {
        try { Field field = Camera.class.getDeclaredField(name); field.setAccessible(true); return field; }
        catch (ReflectiveOperationException error) { throw new IllegalStateException("Minecraft camera changed: " + name, error); }
    }

    private static final class Proxy extends ActorEntity
    {
        private boolean sleeping;
        private Direction bed;
        Proxy(ClientLevel level) { super(mchorse.bbs_mod.BBSMod.ACTOR_ENTITY, level); }
        @Override public boolean isSleeping() { return sleeping; }
        @Override public Direction getBedOrientation() { return bed; }
    }
}
