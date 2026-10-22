package mchorse.bbs_mod.arbeitsplatz;

/**
 * Weiche der geschichteten Klassen (com.mcstudio.schichten.SchichtWeber): welche Schicht -- welcher
 * Codestand einer Session -- gilt gerade. Die Schicht des aktiven Arbeitsplatzes, sonst die Basis (null).
 * Wird von gewobenem Bytecode per Namen gerufen: Name und Signatur nicht aendern.
 */
public final class Schicht
{
    /** Gesetzt, solange clinit$<schicht> laeuft (SchichtStatikLauf): die Weiche meldet dann diese Schicht. */
    private static String erzwungen;

    private Schicht()
    {}

    public static void erzwingen(String schicht)
    {
        erzwungen = schicht;
    }

    public static String aktiv()
    {
        if (erzwungen != null)
        {
            return erzwungen;
        }

        Arbeitsplatz ap = Arbeitsplaetze.schichtKontext();

        return ap == null ? null : ap.schicht;
    }
}
