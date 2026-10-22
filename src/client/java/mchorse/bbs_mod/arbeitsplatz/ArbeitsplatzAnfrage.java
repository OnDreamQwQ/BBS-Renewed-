package mchorse.bbs_mod.arbeitsplatz;

import java.util.concurrent.Callable;

/**
 * Die Arbeitsplatz-Kennung einer HTTP-Anfrage der Steuerschicht ({@code arbeitsplatz=ID}) wandert mit
 * auf den Render-Thread: RenderThread.submit und Minecraft.execute fuehren den Auftrag im Kontext aus.
 */
public final class ArbeitsplatzAnfrage
{
    /** Kennung der laufenden HTTP-Anfrage (gesetzt vom Filter in ArbeitsplatzRouten). */
    public static final ThreadLocal<String> ANFRAGE = new ThreadLocal<>();

    private ArbeitsplatzAnfrage()
    {}

    /**
     * Fuer RenderThread.submit: nimmt die Kennung der HTTP-Anfrage mit auf den Render-Thread.
     * Unbekannte Kennung -> laute Fehlerantwort statt still ins Fenster-Dashboard.
     */
    public static Callable<String> binden(Callable<String> arbeit)
    {
        String id = ANFRAGE.get();

        if (id == null)
        {
            return arbeit;
        }

        return () ->
        {
            Arbeitsplatz ap = Arbeitsplaetze.finden(id);

            if (ap == null)
            {
                return "{\"ok\":false,\"error\":\"unknown arbeitsplatz " + id.replace("\"", "") + "\"}";
            }

            return Arbeitsplaetze.im(ap, () ->
            {
                try
                {
                    return arbeit.call();
                }
                catch (Exception fehler)
                {
                    throw new RuntimeException(fehler);
                }
            });
        };
    }

    /** Wie {@link #binden(Callable)} fuer Auftraege ohne Antwort (Minecraft.execute). Unbekannte Kennung: laut. */
    public static Runnable binden(Runnable arbeit)
    {
        String id = ANFRAGE.get();

        if (id == null)
        {
            return arbeit;
        }

        return () ->
        {
            Arbeitsplatz ap = Arbeitsplaetze.finden(id);

            if (ap == null)
            {
                throw new IllegalStateException("unknown arbeitsplatz " + id);
            }

            Arbeitsplaetze.im(ap, () ->
            {
                arbeit.run();

                return null;
            });
        };
    }
}
