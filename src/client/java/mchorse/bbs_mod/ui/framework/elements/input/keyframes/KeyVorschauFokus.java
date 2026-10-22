package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSSettings;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Thumbnail framing survives the deferred form draw through a weak reference to each tile copy. */
public final class KeyVorschauFokus
{
    private static final float EPS = 1e-3F;

    private record Fokus(Vector3f mitte, float groesse)
    {}

    private static final Map<Form, Fokus> FOKUS = new WeakHashMap<>();

    private KeyVorschauFokus()
    {}

    public static void setzen(Form form, Vector3f center, float diameter)
    {
        if (center.isFinite() && Float.isFinite(diameter) && diameter > 1e-6F)
            FOKUS.put(form, new Fokus(new Vector3f(center), diameter));
    }

    /** Bone -> what changed, for a pose value against the one before (null: rest pose) */
    public static Map<String, String> geaendert(Pose jetzt, Pose davor)
    {
        Map<String, String> out = new LinkedHashMap<>();
        List<String> knochen = new ArrayList<>(jetzt.transforms.keySet());

        if (davor != null) davor.transforms.keySet().forEach(k -> { if (!knochen.contains(k)) knochen.add(k); });
        knochen.sort(String::compareTo);

        for (String k : knochen)
        {
            String text = unterschied(jetzt.transforms.get(k), davor == null ? null : davor.transforms.get(k));

            if (text != null) out.put(k, text);
        }

        return out;
    }

    /** "R X +15°, T Y +0.25" or null when equal (a missing transform counts as rest) */
    public static String unterschied(Transform a, Transform b)
    {
        Transform rest = new Transform();
        Transform x = a == null ? rest : a;
        Transform y = b == null ? rest : b;
        StringBuilder sb = new StringBuilder();

        Vector3f rx = x.getEulerRotation(new Vector3f()), ry = y.getEulerRotation(new Vector3f());
        achsen(sb, "R", MathUtils.toDeg(rx.x - ry.x), MathUtils.toDeg(rx.y - ry.y), MathUtils.toDeg(rx.z - ry.z), "°", 0.05F);
        achsen(sb, "T", x.translate.x - y.translate.x, x.translate.y - y.translate.y, x.translate.z - y.translate.z, "", EPS);
        achsen(sb, "S", x.scale.x - y.scale.x, x.scale.y - y.scale.y, x.scale.z - y.scale.z, "", EPS);

        return sb.isEmpty() ? null : sb.toString();
    }

    /** "head R X +15°" for up to two bones, then "+N" */
    public static String zeile(Map<String, String> geaendert)
    {
        StringBuilder sb = new StringBuilder();
        int i = 0;

        for (Map.Entry<String, String> e : geaendert.entrySet())
        {
            if (i++ == 2)
            {
                return sb.append("  +").append(geaendert.size() - 2).toString();
            }

            sb.append(sb.isEmpty() ? "" : "  ").append(e.getKey()).append(' ').append(e.getValue());
        }

        return sb.toString();
    }

    /** For ModelFormRenderer.renderInUI: the usual full-body matrix, or one framed on the focus */
    public static Matrix4f matrix(Form form, Matrix4f basis, UIContext context, int x1, int y1, int x2, int y2)
    {
        Fokus f = FOKUS.get(form);

        if (f == null)
        {
            return basis;
        }

        float w = x2 - x1;
        float h = y2 - y1;
        float s = Math.min(w, h) / (f.groesse() * 1.2F);
        /* Same turn as getUIMatrix, so the zoomed tile still follows the mouse (or stays frozen) */
        float winkel = BBSSettings.freezeModels.get() ? -MathUtils.PI + MathUtils.PI / 8
            : MathUtils.toRad(context.mouseX - PreviewRegions.anchor(form, (x1 + x2) / 2)) + MathUtils.PI;

        Matrix4f view = new Matrix4f().translate(x1 + w / 2, y1 + h / 2, 40).scale(s, -s, s);
        Vector3f normal = PreviewRegions.normal(form);
        if (normal == null) view.rotateX(MathUtils.PI / 8).rotateY(winkel);
        else
        {
            float yaw = (float) -Math.atan2(normal.x, normal.z);
            float pitch = (float) Math.atan2(normal.y, Math.hypot(normal.x, normal.z));
            float delta = BBSSettings.freezeModels.get() ? 0F : winkel - MathUtils.PI;
            view.rotateX(pitch).rotateY(yaw + delta);
        }
        return view.translate(-f.mitte().x, -f.mitte().y, -f.mitte().z);
    }

    private static void achsen(StringBuilder sb, String art, float x, float y, float z, String einheit, float schwelle)
    {
        float[] w = {x, y, z};

        for (int i = 0; i < 3; i++)
        {
            if (Math.abs(w[i]) < schwelle) continue;

            sb.append(sb.isEmpty() ? "" : ", ").append(art).append(' ').append("XYZ".charAt(i)).append(' ')
                .append(String.format(java.util.Locale.ROOT, einheit.isEmpty() ? "%+.2f" : "%+.0f", w[i])).append(einheit);
        }
    }
}
