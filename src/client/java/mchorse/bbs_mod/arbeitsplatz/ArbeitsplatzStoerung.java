package mchorse.bbs_mod.arbeitsplatz;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * A workplace whose tick threw is set aside instead of taking the shared client down for every session: 7950 died
 * on 2026-10-21 00:19 of an NPE in one session's layer (GoreScene.boneBoxes, a field the layer added, was null in an
 * instance older than the layer) on that session's workplace tick. Same as Paper's guarded entity tick: catch, log,
 * stop ticking that one. The session reads the cause in tat=liste and resumes with tat=fortsetzen.
 */
public final class ArbeitsplatzStoerung
{
    private static final Map<Arbeitsplatz, String> GESTOERT = Collections.synchronizedMap(new WeakHashMap<>());

    private ArbeitsplatzStoerung()
    {}

    /** The cause, null while the workplace runs. */
    public static String grund(Arbeitsplatz ap)
    {
        return GESTOERT.get(ap);
    }

    /** Back to ticking; true when it was set aside. */
    public static boolean fortsetzen(Arbeitsplatz ap)
    {
        return GESTOERT.remove(ap) != null;
    }

    /** Called with what the workplace's tick threw: from now on its tick is skipped, the others go on. */
    public static void anhalten(Arbeitsplatz ap, String wo, Throwable fehler)
    {
        GESTOERT.put(ap, wo + ": " + fehler);
        System.err.println("[arbeitsplatz] " + ap.id + " angehalten (" + wo + "), die anderen laufen weiter -- tat=fortsetzen");
        fehler.printStackTrace();
    }
}
