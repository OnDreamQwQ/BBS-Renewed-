package mchorse.bbs_mod.arbeitsplatz;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interaktionszustand, der in BBS global liegt, aber einem Arbeitsplatz gehoert: Gizmo (Modus, Achse, Zug),
 * Hover/Gimbal/Achsenlinien, Platzierungs-Zug, Pose-Mischung, Erstklick, Pipette, letztes Tastenereignis.
 * Der Kontextwechsel sichert die Werte des vorigen Kontexts und setzt die des neuen ein -- die 45 Stellen,
 * die {@code Gizmo.INSTANCE} lesen, bleiben unveraendert. Neuer Arbeitsplatz: Modi wie im Fenster, Verweise null.
 * Kein frischer Gizmo: seine Feldinitialisierer legen GPU-Puffer an (StencilFormFramebuffer), die nie frei kaemen.
 */
final class ArbeitsplatzZustand
{
    /** Klasse#Feld; alle statisch und ohne Startwert (Nullwert ist der Ausgangszustand). */
    private static final String[] STATISCH = {
        "mchorse.bbs_mod.ui.utils.GizmoHover#ueber", "mchorse.bbs_mod.ui.utils.GizmoGimbal#gesetzt",
        "mchorse.bbs_mod.ui.utils.GizmoGimbal#gueltig", "mchorse.bbs_mod.ui.utils.GizmoAchsenLinien#voransicht",
        "mchorse.bbs_mod.ui.utils.GizmoAchsenLinien#frisch", "mchorse.bbs_mod.ui.utils.GizmoAchsenLinien#strecken",
        "mchorse.bbs_mod.ui.utils.GizmoAchsenLinien#zweiDZuletzt", "mchorse.bbs_mod.ui.film.UIPlacementGizmo#ziehtGerade",
        "mchorse.bbs_mod.ui.film.replays.PoseMischung#aktiv", "mchorse.bbs_mod.ui.film.controller.ErstKlick#offen",
        "mchorse.bbs_mod.ui.film.controller.ErstKlick#x", "mchorse.bbs_mod.ui.film.controller.ErstKlick#y",
        "mchorse.bbs_mod.ui.film.controller.ErstKlick#bis", "mchorse.bbs_mod.ui.film.controller.ZielPipette#besitzer",
        "mchorse.bbs_mod.ui.film.controller.ZielPipette#rueckruf", "mchorse.bbs_mod.ui.utils.keys.KeyCombo#ereignis",
        /* Halten das zuletzt zeichnende Film-Panel -- geteilt hielten sie geschlossene Dashboards lebend */
        "mchorse.bbs_mod.film.regie.RegieWelt#editorPanel", "mchorse.bbs_mod.ui.film.FilmKameraAnsicht#durchgang",
        /* Video size mode of the film editor: shared, an open workplace editor switched the window to the video size
         * (2026-10-19: base context 1450x550 in a 1280x720 window, the leased surface was cropped) */
        "mchorse.bbs_mod.client.BBSRendering#customSize", "mchorse.bbs_mod.client.BBSRendering#width",
        "mchorse.bbs_mod.client.BBSRendering#height",
    };

    private static List<Field> statisch;
    private static List<Field> gizmo;
    private static Object gizmoInstanz;
    /** Gesicherte Werte je Kontext (null-Schluessel = Fenster). */
    private static final Map<Arbeitsplatz, Object[]> GESICHERT = new HashMap<>();

    private ArbeitsplatzZustand()
    {}

    /** Von {@code von} nach {@code nach} wechseln (beide duerfen null = Fenster sein). */
    static void wechseln(Arbeitsplatz von, Arbeitsplatz nach)
    {
        if (von == nach)
        {
            return;
        }

        try
        {
            felder();

            try
            {
                tauschen(von, nach);
            }
            catch (NullPointerException veraltet)
            {
                /* Hotswap mit erweiterter Redefinition (JBR) laesst die gemerkten Fields einer neu definierten
                 * Klasse ohne Accessor zurueck: Field.get warf "this.getter is null" und riss den gemeinsamen
                 * Client mit (Probe, 2026-10-20, zweiter Swap von FilmKameraAnsicht). Neu aufloesen, nochmal. */
                statisch = null;
                felder();
                tauschen(von, nach);
            }
        }
        catch (ReflectiveOperationException fehler)
        {
            throw new IllegalStateException("Arbeitsplatz-Zustand nicht tauschbar (BBS geaendert?)", fehler);
        }
    }

    private static void tauschen(Arbeitsplatz von, Arbeitsplatz nach) throws ReflectiveOperationException
    {
        /* Nur das Fenster oder einen LEBENDEN Arbeitsplatz sichern: die Route "schliessen" laeuft selbst im
         * Kontext des Arbeitsplatzes -- beim Verlassen legte sie den gerade geschlossenen wieder an (Leck). */
        if (von == null || Arbeitsplaetze.finden(von.id) == von)
        {
            GESICHERT.put(von, lesen());
        }

        schreiben(GESICHERT.containsKey(nach) ? GESICHERT.get(nach) : anfang());
        SchichtStatikWerte.tauschen(nach == null ? null : nach.schicht);
    }

    static void vergessen(Arbeitsplatz ap)
    {
        GESICHERT.remove(ap);
    }

    private static void felder() throws ReflectiveOperationException
    {
        if (statisch != null)
        {
            return;
        }

        List<Field> s = new ArrayList<>();

        for (String eintrag : STATISCH)
        {
            String[] t = eintrag.split("#");
            Field f = Class.forName(t[0]).getDeclaredField(t[1]);

            f.setAccessible(true);
            s.add(f);
        }

        Class<?> g = Class.forName("mchorse.bbs_mod.ui.utils.Gizmo");
        List<Field> gf = new ArrayList<>();

        for (Field f : g.getDeclaredFields())
        {
            boolean matrix = f.getType() == org.joml.Matrix4f.class;

            if (!Modifier.isStatic(f.getModifiers()) && (!Modifier.isFinal(f.getModifiers()) || matrix))
            {
                f.setAccessible(true);
                gf.add(f);
            }
        }

        gizmoInstanz = g.getField("INSTANCE").get(null);
        gizmo = gf;
        statisch = s;
    }

    private static Object[] lesen() throws ReflectiveOperationException
    {
        Object[] w = new Object[statisch.size() + gizmo.size()];

        for (int i = 0; i < statisch.size(); i++)
        {
            w[i] = statisch.get(i).get(null);
        }

        for (int i = 0; i < gizmo.size(); i++)
        {
            Object v = gizmo.get(i).get(gizmoInstanz);

            w[statisch.size() + i] = v instanceof org.joml.Matrix4f m ? new org.joml.Matrix4f(m) : v;
        }

        return w;
    }

    private static void schreiben(Object[] w) throws ReflectiveOperationException
    {
        for (int i = 0; i < statisch.size(); i++)
        {
            statisch.get(i).set(null, w[i]);
        }

        for (int i = 0; i < gizmo.size(); i++)
        {
            Field f = gizmo.get(i);

            if (f.getType() == org.joml.Matrix4f.class)
            {
                ((org.joml.Matrix4f) f.get(gizmoInstanz)).set((org.joml.Matrix4f) w[statisch.size() + i]);
            }
            else
            {
                f.set(gizmoInstanz, w[statisch.size() + i]);
            }
        }
    }

    /** Statics: Nullwerte. Gizmo: Modi (Enums, Zahlen) und Matrizen wie gerade, Verweise null, Merker false. */
    private static Object[] anfang() throws ReflectiveOperationException
    {
        Object[] w = lesen();

        for (int i = 0; i < w.length; i++)
        {
            Field f = i < statisch.size() ? statisch.get(i) : gizmo.get(i - statisch.size());
            Class<?> t = f.getType();
            boolean behalten = i >= statisch.size() && (t.isEnum() || (t.isPrimitive() && t != boolean.class) || t == org.joml.Matrix4f.class);

            if (!behalten)
            {
                w[i] = nullwert(t);
            }
        }

        return w;
    }

    /** Als Methode: eine ?:-Kette aus Integer/Long/Float wuerde numerisch hochgestuft und das null entpackt (NPE). */
    private static Object nullwert(Class<?> t)
    {
        if (t == boolean.class)
        {
            return Boolean.FALSE;
        }

        if (t == int.class)
        {
            return 0;
        }

        if (t == long.class)
        {
            return 0L;
        }

        if (t == float.class)
        {
            return 0F;
        }

        return t == double.class ? (Object) 0D : null;
    }
}
