package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.settings.values.IValueListener;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.utils.keyframes.Keyframe;
import mchorse.bbs_mod.utils.pose.Pose;
import mchorse.bbs_mod.utils.pose.PoseTransform;
import mchorse.bbs_mod.utils.pose.Transform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Die Rechnung hinter Breakdowner (Shift+E, Push, Relax) und Tween-Regler: die Pose am Cursor zwischen
 * dem Key davor und danach. Schreibt die gewaehlten Knochen (keine gewaehlt: alle) in den Key am Cursor
 * und legt ihn an, wenn keiner da ist; {@link #beenden} behaelt oder stellt alles zurueck.
 *
 * <p>Regler-Arten nach Houdinis Animationsleiste und animBots Tween Machine, f von -1 bis 1 (darueber
 * hinaus = Ueberziehen): TWEEN mischt die Nachbarn (Mitte = halb), NACHBAR zieht die jetzige Pose zum
 * Key davor bzw. danach (Mitte = unveraendert), PUSH_RELAX links zur Breakdown-Pose, rechts von ihr weg.</p>
 */
public final class PoseMischung
{
    public static final int BREAKDOWN = 0;
    public static final int PUSH = 1;
    public static final int RELAX = 2;
    public static final int TWEEN = 3;
    public static final int NACHBAR = 4;
    public static final int PUSH_RELAX = 5;

    /** Haelt den Undo-Block zusammen, solange ein Regler-Zug laeuft (PoseBreakdowner.laeuft) */
    private static PoseMischung aktiv;

    final UIKeyframeSheet sheet;
    final float zeitAnteil;
    private final Keyframe<Pose> davor;
    private final Keyframe<Pose> danach;
    private final Keyframe<Pose> ziel;
    private final boolean neu;
    private final List<String> knochen;
    private final Map<String, PoseTransform> vorher = new HashMap<>();

    public static boolean laeuftGerade()
    {
        return aktiv != null;
    }

    /** null, wenn vor oder nach dem Cursor kein Key liegt (oder kein Key angelegt werden kann) */
    @SuppressWarnings("unchecked")
    public static PoseMischung starten(UIKeyframeSheet sheet, float tick, Collection<String> gewaehlt)
    {
        Keyframe<Pose> davor = null;
        Keyframe<Pose> danach = null;
        boolean vorhanden = false;

        for (Object o : sheet.channel.getKeyframes())
        {
            Keyframe<Pose> k = (Keyframe<Pose>) o;

            if (k.getTick() < tick) davor = k;
            else if (k.getTick() > tick && danach == null) danach = k;
            else if (k.getTick() == tick) vorhanden = true;
        }

        if (davor == null || danach == null)
        {
            return null;
        }

        Set<String> knochen = new LinkedHashSet<>(gewaehlt);

        if (knochen.isEmpty())
        {
            knochen.addAll(davor.getValue().transforms.keySet());
            knochen.addAll(danach.getValue().transforms.keySet());
        }

        Keyframe<Pose> ziel = UIReplaysEditorUtils.ensureKeyframe(sheet, tick);

        return ziel == null ? null : new PoseMischung(sheet, davor, danach, ziel, !vorhanden, new ArrayList<>(knochen),
            (tick - davor.getTick()) / (danach.getTick() - davor.getTick()));
    }

    private PoseMischung(UIKeyframeSheet sheet, Keyframe<Pose> davor, Keyframe<Pose> danach, Keyframe<Pose> ziel, boolean neu, List<String> knochen, float zeitAnteil)
    {
        this.sheet = sheet;
        this.davor = davor;
        this.danach = danach;
        this.ziel = ziel;
        this.neu = neu;
        this.knochen = knochen;
        this.zeitAnteil = zeitAnteil;

        for (String bone : knochen)
        {
            PoseTransform alt = ziel.getValue().transforms.get(bone);

            this.vorher.put(bone, alt == null ? null : (PoseTransform) alt.copy());
        }
    }

    /** Regler-Zug: ab hier gehoeren alle Aenderungen zu einem Undo-Schritt */
    public PoseMischung halten()
    {
        aktiv = this;

        return this;
    }

    public void anwenden(int art, float f)
    {
        Pose pose = this.ziel.getValue();

        this.ziel.preNotify();

        for (String bone : this.knochen)
        {
            PoseTransform a = this.davor.getValue().transforms.get(bone);
            PoseTransform b = this.danach.getValue().transforms.get(bone);
            float t = art == TWEEN ? (f + 1F) / 2F : f;

            if ((art == BREAKDOWN || art == TWEEN) && t >= 0F && t <= 1F)
            {
                /* Ganze PoseTransforms im Bereich: Farben und Rig-Werte mischen mit */
                PoseTransform mix = (PoseTransform) (a == null ? new PoseTransform() : a).copy();

                mix.lerp(b == null ? new PoseTransform() : b, t);
                pose.get(bone).copy(mix);

                continue;
            }

            /* Reine Transforms: Ueberziehen extrapoliert, Farben oder Rig-Werte duerfen nicht aus dem Bereich laufen */
            Transform jetzt = mischen(art, t, a, b, this.vorher.get(bone));
            PoseTransform wert = pose.get(bone);

            wert.translate.set(jetzt.translate);
            wert.scale.set(jetzt.scale);
            wert.rotate.set(jetzt.rotate);
            wert.quat.set(jetzt.quat);
            wert.rotationMode = jetzt.rotationMode;
        }

        this.ziel.postNotify();
    }

    private Transform mischen(int art, float f, PoseTransform a, PoseTransform b, PoseTransform alt)
    {
        Transform vor = new Transform();
        Transform nach = new Transform();
        Transform jetzt = new Transform();

        vor.copy(a == null ? new PoseTransform() : a);
        nach.copy(b == null ? new PoseTransform() : b);
        jetzt.copy(alt == null ? new PoseTransform() : alt);

        if (art == BREAKDOWN || art == TWEEN)
        {
            vor.lerp(nach, f);

            return vor;
        }

        if (art == NACHBAR)
        {
            jetzt.lerp(f < 0F ? vor : nach, Math.abs(f));

            return jetzt;
        }

        /* Push/Relax: die lineare Mischung der Nachbarn am Cursor ist die Bezugspose */
        vor.lerp(nach, this.zeitAnteil);

        if (art == PUSH || art == PUSH_RELAX && f > 0F)
        {
            vor.lerp(jetzt, 1F + Math.abs(f));

            return vor;
        }

        jetzt.lerp(vor, Math.abs(f));

        return jetzt;
    }

    public void beenden(boolean behalten)
    {
        if (!behalten)
        {
            Pose pose = this.ziel.getValue();

            this.ziel.preNotify();

            for (Map.Entry<String, PoseTransform> e : this.vorher.entrySet())
            {
                if (e.getValue() == null) pose.transforms.remove(e.getKey());
                else pose.get(e.getKey()).copy(e.getValue());
            }

            this.ziel.postNotify();

            if (this.neu)
            {
                this.sheet.channel.remove(this.sheet.channel.getKeyframes().indexOf(this.ziel));
            }
        }

        /* Den Undo-Block versiegeln, wie die Transform-Gesten (UIPoseTransforms.endGesture) */
        this.ziel.preNotify(IValueListener.FLAG_UNMERGEABLE);

        if (aktiv == this)
        {
            aktiv = null;
        }
    }
}
