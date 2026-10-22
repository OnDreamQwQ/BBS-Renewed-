package mchorse.bbs_mod.arbeitsplatz;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Statische Werte, die der statische Initialisierer einer Schicht anders belegt (Vertexformat, Register, Startwerte):
 * ein Redefine laesst {@code <clinit>} nie erneut laufen, und ein Feld hat nur einen Wert fuer alle Arbeitsplaetze.
 * Der Einspieler (com.mcstudio.schichten.SchichtEinspielen) laesst {@code clinit$<schicht>} einmal laufen und legt die
 * Werte hier ab; der Kontextwechsel tauscht sie ein und aus wie ArbeitsplatzZustand -- jeder Code, auch ungeschichteter,
 * sieht im Arbeitsplatz die Werte seiner Schicht. Render-Thread.
 */
public final class SchichtStatikWerte
{
    /** Schicht -> Feld -> Wert der Schicht (gilt, solange die Schicht nicht eingetauscht ist). */
    private static final Map<String, Map<Field, Object>> WERTE = new HashMap<>();
    /** Basiswerte der Felder, solange eine Schicht eingetauscht ist. */
    private static final Map<Field, Object> BASIS = new HashMap<>();
    private static String drin;

    private SchichtStatikWerte()
    {}

    /** Kontextwechsel: die Werte von {@code schicht} (null = Basis) in die Felder. */
    public static void tauschen(String schicht)
    {
        if (schicht == null ? drin == null : schicht.equals(drin))
        {
            return;
        }

        try
        {
            if (drin != null)
            {
                Map<Field, Object> w = WERTE.get(drin);

                for (Field f : w.keySet())
                {
                    w.put(f, f.get(null));
                    f.set(null, BASIS.remove(f));
                }

                drin = null;
            }

            Map<Field, Object> w = schicht == null ? null : WERTE.get(schicht);

            if (w != null)
            {
                for (Map.Entry<Field, Object> e : w.entrySet())
                {
                    BASIS.put(e.getKey(), e.getKey().get(null));
                    e.getKey().set(null, e.getValue());
                }

                drin = schicht;
            }
        }
        catch (IllegalAccessException fehler)
        {
            throw new IllegalStateException("Statische Werte der Schicht nicht tauschbar", fehler);
        }
    }

    /**
     * Ersetzt die Werte einer Schicht. {@code berechnen} laeuft mit den Basiswerten in den Feldern (keine Schicht
     * eingetauscht) und liefert die Werte der Schicht; danach gilt wieder der Kontext von vorher.
     */
    public static void setzen(String schicht, Supplier<Map<Field, Object>> berechnen)
    {
        String war = drin;

        tauschen(null);

        try
        {
            Map<Field, Object> w = new LinkedHashMap<>(berechnen.get());

            if (w.isEmpty())
            {
                WERTE.remove(schicht);
            }
            else
            {
                WERTE.put(schicht, w);
            }
        }
        finally
        {
            tauschen(war);
        }
    }

    public static Map<String, Integer> liste()
    {
        Map<String, Integer> r = new LinkedHashMap<>();

        WERTE.forEach((s, w) -> r.put(s, w.size()));

        return r;
    }
}
