package mchorse.bbs_mod.arbeitsplatz;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Aufgeschobene Arbeit behaelt ihren Arbeitsplatz: wer etwas waehrend eines Arbeitsplatz-Durchgangs
 * anmeldet und spaeter (z.B. im Client-Tick) abarbeitet, merkt sich hier den Kontext und fuehrt die
 * Arbeit darin aus. Gemessen 2026-10-18: Nano-Flaechen malen im Tick -- ohne das zeichnete eine
 * geschichtete Statusleiste immer die Basis-Fassung.
 *
 * <p>Der Wert ist eine schwache Referenz: ein starker Arbeitsplatz hielte ueber sein Dashboard den schwachen
 * Schluessel (die Flaeche) fest -- die WeakHashMap gab dann nie etwas frei (gemessen: geschlossene Dashboards
 * blieben ueber KONTEXT lebend). Geschlossene Arbeitsplaetze werden beim Abarbeiten uebersprungen.</p>
 */
public final class Aufgeschoben
{
    private static final Map<Object, java.lang.ref.WeakReference<Arbeitsplatz>> KONTEXT = new WeakHashMap<>();

    private Aufgeschoben()
    {}

    /** Beim Anmelden: merkt den aktiven Arbeitsplatz (oder keinen) und gibt {@code was} zurueck. */
    public static <T> T merken(T was)
    {
        Arbeitsplatz ap = Arbeitsplaetze.aktuell();

        if (ap == null)
        {
            KONTEXT.remove(was);
        }
        else
        {
            KONTEXT.put(was, new java.lang.ref.WeakReference<>(ap));
        }

        return was;
    }

    /** Beim Abarbeiten: im gemerkten Arbeitsplatz ausfuehren, sonst ohne. */
    public static void ausfuehren(Object was, Runnable arbeit)
    {
        java.lang.ref.WeakReference<Arbeitsplatz> ref = KONTEXT.get(was);
        Arbeitsplatz ap = ref == null ? null : ref.get();

        if (ref != null && (ap == null || Arbeitsplaetze.finden(ap.id) != ap))
        {
            /* Gehoerte einem inzwischen geschlossenen Arbeitsplatz: nichts mehr zu tun */
            KONTEXT.remove(was);

            return;
        }

        if (ap == null)
        {
            arbeit.run();

            return;
        }

        Arbeitsplaetze.im(ap, () ->
        {
            arbeit.run();

            return null;
        });
    }
}
