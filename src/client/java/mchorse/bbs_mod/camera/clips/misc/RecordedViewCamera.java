package mchorse.bbs_mod.camera.clips.misc;

import mchorse.bbs_mod.actions.types.PlayerActionState;
import mchorse.bbs_mod.camera.data.Position;
import mchorse.bbs_mod.forms.entities.IEntity;
import net.minecraft.client.CameraType;
import net.minecraft.core.Direction;

/** Uses Vanilla's camera alignment and collision; tracker offsets remain editable. */
public final class RecordedViewCamera
{
    private RecordedViewCamera() {}

    public static boolean apply(TrackerClientClip tracker, IEntity entity, float delta, Position result)
    {
        var view = PlayerActionState.view(entity, delta);
        if (view == null) return false;
        var clip = view.clip();
        float source = clip.sourceTick(view.tick());
        CameraType mode = CameraType.valueOf(clip.perspective.get());
        boolean sleep = clip.pose.get().equals("SLEEPING");
        float eye = clip.eye.interpolate(source, (double) entity.getEyeHeight()).floatValue();
        if (clip.get("recorded_pose") instanceof mchorse.bbs_mod.settings.values.core.ValueString original
            && !original.get().equals(clip.pose.get()))
        {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            var pose = clip.pose.get().isEmpty() ? entity.getEntityPose() : net.minecraft.world.entity.Pose.valueOf(clip.pose.get());
            float scale = clip.get("recorded_scale") instanceof mchorse.bbs_mod.settings.values.numeric.ValueFloat value ? value.get() : 1F;
            eye = player.getEyeHeight(pose) / player.getScale() * scale;
        }
        Position camera = VanillaPlayerCamera.sample(entity, delta, mode,
            eye, clip.distance.get(),
            sleep, Direction.valueOf(clip.bedDirection.get()));
        double yaw = Math.toRadians(camera.angle.yaw - 180F);
        var offset = tracker.offset.get();
        camera.point.x += offset.x * Math.cos(yaw) - offset.z * Math.sin(yaw);
        camera.point.y += offset.y;
        camera.point.z += offset.x * Math.sin(yaw) + offset.z * Math.cos(yaw);
        camera.angle.yaw += (float) tracker.angle.get().y;
        camera.angle.pitch += (float) tracker.angle.get().x;
        camera.angle.roll = (float) tracker.angle.get().z;
        camera.angle.fov = clip.fov.get() >= 0F ? clip.fov.get()
            : clip.fieldOfView.interpolate(source, (double) tracker.fov.get()).floatValue();
        result.copy(camera);
        return true;
    }

    public static boolean active()
    {
        return TrackerClientClip.currentEntity != null && PlayerActionState.view(
            TrackerClientClip.currentEntity, TrackerClientClip.currentTickDelta) != null;
    }

    public static boolean hidesBody(IEntity entity, float delta)
    {
        if (entity != TrackerClientClip.currentEntity) return false;
        var view = PlayerActionState.view(entity, delta);
        return view != null && view.clip().perspective.get().equals("FIRST_PERSON");
    }

    public static mchorse.bbs_mod.ui.utils.Area viewport(mchorse.bbs_mod.ui.utils.Area area)
    {
        if (!active()) return area;
        var size = mchorse.bbs_mod.utils.joml.Vectors.resize(mchorse.bbs_mod.BBSSettings.videoWidth.get()
            / (float) mchorse.bbs_mod.BBSSettings.videoHeight.get(), area.w, area.h);
        return new mchorse.bbs_mod.ui.utils.Area(area.mx() - size.x / 2, area.my() - size.y / 2, size.x, size.y);
    }

    public static float bob(float delta, float fallback)
    {
        var view = PlayerActionState.view(TrackerClientClip.currentEntity, delta);
        return view == null ? fallback : view.clip().bob.interpolate(view.clip().sourceTick(view.tick()), (double) fallback).floatValue();
    }

    public static float walk(float delta, float fallback)
    {
        var view = PlayerActionState.view(TrackerClientClip.currentEntity, delta);
        return view == null ? fallback : view.clip().walk.interpolate(view.clip().sourceTick(view.tick()), (double) fallback).floatValue();
    }

    public static Float handFov()
    {
        var view = PlayerActionState.view(TrackerClientClip.currentEntity, TrackerClientClip.currentTickDelta);
        return view == null ? null : view.clip().handFieldOfView.interpolate(view.clip().sourceTick(view.tick()), 70D).floatValue();
    }
}
