package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.forms.FormUtils;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.settings.values.base.BaseValueBasic;
import mchorse.bbs_mod.ui.film.FilmAutoKey;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.Pair;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.Transform;

/**
 * Auto-Key/C3 an einem Tick OHNE Key: {@link FilmAutoKey#transform} gibt bei jedem Aufruf eine neue
 * interpolierte KOPIE aus. Die Proben des Gizmo-Zugs (Jacobi-Matrix, Drehachsen) stoerten damit ein
 * Objekt, das der Render nie liest: Jacobi null, {@code invertedJacobian} fiel auf die Einheit zurueck,
 * getipptes G X 2 schob 2 rohe Knocheneinheiten statt 2 Bloecke (34.13 an steve; gemessen 2026-10-18,
 * erst der zweite G-Zug traf, weil der erste den Key angelegt hatte). Der Abtaster ruft das hier nach
 * {@code applyProperties}: die festgehaltene Probe-Kopie geht in die ausgewertete Pose der Figur, genau
 * dorthin, wo der Key des ersten Schreibens sie hinlegen wird. Nur Laufzeitwert, die Daten bleiben unberuehrt.
 */
public final class ProbeAmCursor
{
    private ProbeAmCursor()
    {}

    /** Ob {@code transform} gerade eine abgekoppelte Kopie bearbeitet (dieselbe Bedingung wie FilmAutoKey) */
    public static boolean frei(UIFilmPanel panel, UIPropTransform transform)
    {
        UIKeyframeSheet sheet = sheet(panel);

        if (sheet == null || !FilmAutoKey.isEditing(transform) || panel.getController().isTransformRecording())
        {
            return false;
        }

        float tick = panel.getCursor(0F);

        for (Object key : sheet.channel.getKeyframes())
        {
            if (((Keyframe<?>) key).getTick() == tick)
            {
                return false;
            }
        }

        return true;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void einspeisen(UIFilmPanel panel, Form form, Transform probe)
    {
        UIKeyframeSheet sheet = sheet(panel);
        BaseValueBasic property = sheet == null || form == null ? null : FormUtils.getProperty(form, sheet.id);

        if (property == null)
        {
            return;
        }

        Object wert = property.getRuntimeValue() != null ? property.getRuntimeValue() : property.getOriginalValue();

        if (wert instanceof Pose pose)
        {
            Pair<String, Boolean> knochen = panel.replayEditor.keyframeEditor.getBone();

            if (knochen == null || knochen.a == null)
            {
                return;
            }

            /* Kopie beim Schreiben: ohne Laufzeitwert zeigte get() die gespeicherten Daten */
            Pose laufzeit = property.getRuntimeValue() == null ? pose.copy() : pose;

            laufzeit.get(knochen.a.substring(Math.min(sheet.id.lastIndexOf('/') + 1, knochen.a.length()))).copy(probe);
            property.setRuntimeValue(laufzeit);
        }
        else if (wert instanceof Transform transform)
        {
            Transform laufzeit = property.getRuntimeValue() == null ? transform.copy() : transform;

            laufzeit.copy(probe);
            property.setRuntimeValue(laufzeit);
        }
    }

    private static UIKeyframeSheet sheet(UIFilmPanel panel)
    {
        UIKeyframeEditor editor = panel == null ? null : panel.replayEditor.keyframeEditor;
        Keyframe<?> vorlage = editor == null || editor.editor == null ? null : editor.editor.getKeyframe();

        return vorlage == null ? null : editor.view.getGraph().getSheet(vorlage);
    }
}
