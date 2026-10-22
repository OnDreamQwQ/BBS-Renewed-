package mchorse.bbs_mod.ui.film.replays.multi;

import mchorse.bbs_mod.utils.joml.Matrices;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;
import org.joml.Vector3f;

import java.util.HashSet;
import java.util.Set;

/** Sparse changes preserve each target's untouched bones and transform components. */
final class ReplayValueDelta
{
    private ReplayValueDelta() {}

    static Object apply(Object before, Object after, Object target, boolean relative, boolean scale)
    {
        if (before instanceof Pose a && after instanceof Pose b && target instanceof Pose c)
        {
            Pose result = c.copy();
            Set<String> bones = new HashSet<>(a.transforms.keySet());
            bones.addAll(b.transforms.keySet());
            for (String bone : bones)
            {
                PoseTransform old = a.transforms.getOrDefault(bone, new PoseTransform());
                PoseTransform now = b.transforms.getOrDefault(bone, new PoseTransform());
                if (!old.equals(now)) transform(old, now, result.get(bone), relative);
            }
            return result;
        }
        if (before instanceof Transform a && after instanceof Transform b && target instanceof Transform c)
        {
            Transform result = c.copy();
            transform(a, b, result, relative);
            return result;
        }
        if (before instanceof Number a && after instanceof Number b && target instanceof Number c)
        {
            double value = number(a.doubleValue(), b.doubleValue(), c.doubleValue(), relative, scale);
            if (target instanceof Integer) return (int) Math.round(value);
            if (target instanceof Long) return Math.round(value);
            if (target instanceof Float) return (float) value;
            return value;
        }
        return after;
    }

    private static double number(double before, double after, double target, boolean relative, boolean scale)
    {
        if (before == after) return target;
        if (!relative) return after;
        return scale && before != 0D ? target * after / before : target + after - before;
    }

    private static void vector(Vector3f before, Vector3f after, Vector3f target, boolean relative, boolean scale)
    {
        target.set((float) number(before.x, after.x, target.x, relative, scale),
            (float) number(before.y, after.y, target.y, relative, scale),
            (float) number(before.z, after.z, target.z, relative, scale));
    }

    private static void transform(Transform before, Transform after, Transform target, boolean relative)
    {
        vector(before.translate, after.translate, target.translate, relative, false);
        vector(before.pivot, after.pivot, target.pivot, relative, false);
        vector(before.scale, after.scale, target.scale, relative, true);
        Vector3f oldRotation = before.getEulerRotation(new Vector3f());
        Vector3f newRotation = after.getEulerRotation(new Vector3f());
        Vector3f rotation = target.getEulerRotation(new Vector3f());
        if (before.rotationMode != after.rotationMode)
        {
            if (after.rotationMode == Transform.RotationMode.QUATERNION) target.setModeQuaternion();
            else target.setModeEuler();
        }
        if (!oldRotation.equals(newRotation))
        {
            vector(oldRotation, newRotation, rotation, relative, false);
            if (target.rotationMode == Transform.RotationMode.QUATERNION)
                target.quat.set(Matrices.toQuaternionZYXRadians(rotation.x, rotation.y, rotation.z));
            else target.rotate.set(rotation);
        }
        if (before instanceof PoseTransform a && after instanceof PoseTransform b && target instanceof PoseTransform c)
        {
            if (a.fix != b.fix) c.fix = b.fix;
            if (a.lighting != b.lighting) c.lighting = b.lighting;
            if (!a.color.equals(b.color)) c.color.set(b.color.r, b.color.g, b.color.b, b.color.a);
            if (!a.overlay.equals(b.overlay)) c.overlay.set(b.overlay.r, b.overlay.g, b.overlay.b, b.overlay.a);
            if (a.visible != b.visible) c.visible = b.visible;
            Set<String> properties = new HashSet<>(a.rigProperties.keySet());
            properties.addAll(b.rigProperties.keySet());
            for (String key : properties)
            {
                if (java.util.Objects.equals(a.rigProperties.get(key), b.rigProperties.get(key))) continue;
                if (b.rigProperties.containsKey(key)) c.rigProperties.put(key, b.rigProperties.get(key));
                else c.rigProperties.remove(key);
            }
        }
    }
}
