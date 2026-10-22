package mchorse.bbs_mod.ui.film;

import com.mojang.blaze3d.pipeline.TextureTarget;
import mchorse.bbs_mod.arbeitsplatz.Arbeitsplaetze;
import mchorse.bbs_mod.camera.clips.CameraClipContext;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The docked camera view's state, once for the window and once per workplace: each workplace has its
 * own dock, size and target. A holder instead of statics in ArbeitsplatzZustand.STATISCH, whose array
 * is fixed at class init and cannot grow in a running client.
 */
final class KameraAnsichtStand
{
    private static final KameraAnsichtStand FENSTER = new KameraAnsichtStand();
    private static final Map<Object, KameraAnsichtStand> JE = new WeakHashMap<>();

    /** What the view shows: {@link #welt} copied with opaque alpha */
    TextureTarget ziel;
    /** The world pass's target; it clears to the fog colour with alpha 0, which the GUI shader discards */
    TextureTarget welt;
    long sichtbarBis;
    int wunschB;
    int wunschH;
    boolean kaputt;
    CameraClipContext kontext;

    static KameraAnsichtStand aktuell()
    {
        Object ap = Arbeitsplaetze.aktuell();

        return ap == null ? FENSTER : JE.computeIfAbsent(ap, (k) -> new KameraAnsichtStand());
    }

    /**
     * The window draws every frame: seen in the last quarter second. A workplace draws on request, seconds
     * apart (the quarter second had always run out, its dock stayed black): seen in its last UI pass, used
     * up by this world pass.
     */
    boolean sichtbar()
    {
        if (this == FENSTER)
        {
            return System.currentTimeMillis() <= this.sichtbarBis;
        }

        boolean ja = this.sichtbarBis != 0L;

        this.sichtbarBis = 0L;

        return ja;
    }

    /** The current context's target is dropped; a workplace's entry with it */
    static void freigeben()
    {
        Object ap = Arbeitsplaetze.aktuell();
        freigeben(ap == null ? FENSTER : JE.remove(ap));
    }

    static void freigeben(KameraAnsichtStand s)
    {
        if (s == null)
        {
            return;
        }

        if (s.ziel != null)
        {
            s.ziel.destroyBuffers();
            s.ziel = null;
        }

        if (s.welt != null)
        {
            s.welt.destroyBuffers();
            s.welt = null;
        }
    }
}
