package mchorse.bbs_mod.arbeitsplatz;

import mchorse.bbs_mod.ui.dashboard.UIDashboard;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Loest beim Schliessen eines Arbeitsplatzes die Rueckrufe, die sein Dashboard an globalen Einstellungen
 * angemeldet hat. Gemessen 2026-10-18: UIFilmPanel meldet im Konstruktor sechs postCallbacks an BBSSettings an
 * und nie ab -- jedes geschlossene Dashboard blieb lebend (6 Rueckrufe an videoWidth = 6 Panels, 3 davon zu).
 * Gesucht wird generisch: jeder Rueckruf, dessen eingefangene Felder das Dashboard oder eines seiner Panels sind.
 */
final class ArbeitsplatzAufraeumen
{
    private ArbeitsplatzAufraeumen()
    {}

    /**
     * GPU-Speicher, den ein Dashboard nie selbst freigibt -- im Fenster lebt es ewig. Gemessen 2026-10-19: je Runde
     * mit acht geschlossenen Arbeitsplaetzen blieben 64-320 MiB VRAM liegen, bis der VRAM-Waechter den Client beendete.
     * Render-Thread; danach zeichnet das Dashboard nie wieder.
     */
    static void gpuFreigeben(UIDashboard dashboard)
    {
        java.util.ArrayDeque<Object> offen = new java.util.ArrayDeque<>(dashboard.getPanels().panels);
        Set<Object> gesehen = Collections.newSetFromMap(new IdentityHashMap<>());

        for (Object start : new Object[] {dashboard.main, dashboard.overlay})
        {
            if (start != null)
            {
                offen.add(start);
            }
        }

        while (!offen.isEmpty())
        {
            Object el = offen.poll();

            if (el == null || !gesehen.add(el))
            {
                continue;
            }

            if (el instanceof com.mcstudio.nano.NanoFlaeche flaeche)
            {
                com.mcstudio.nano.NanoRessourcen.freigebenFuer(flaeche);
            }

            if (el instanceof mchorse.bbs_mod.ui.film.UIFilmPanel film)
            {
                film.getController().getStencil().freigeben();
            }

            if (el instanceof mchorse.bbs_mod.ui.framework.elements.UIElement element)
            {
                offen.addAll(element.getChildren());
            }
        }
    }

    /** @return Zahl der geloesten Rueckrufe */
    static int rueckrufeLoesen(UIDashboard dashboard)
    {
        Set<Object> eigen = Collections.newSetFromMap(new IdentityHashMap<>());
        int geloest = 0;

        eigen.add(dashboard);
        eigen.addAll(dashboard.getPanels().panels);

        try
        {
            Field pre = mchorse.bbs_mod.settings.values.base.BaseValue.class.getDeclaredField("preCallbacks");
            Field post = mchorse.bbs_mod.settings.values.base.BaseValue.class.getDeclaredField("postCallbacks");

            pre.setAccessible(true);
            post.setAccessible(true);

            for (Field f : mchorse.bbs_mod.BBSSettings.class.getDeclaredFields())
            {
                if (!Modifier.isStatic(f.getModifiers()) || !mchorse.bbs_mod.settings.values.base.BaseValue.class.isAssignableFrom(f.getType()))
                {
                    continue;
                }

                f.setAccessible(true);

                Object wert = f.get(null);

                if (wert != null)
                {
                    geloest += loesen((List<?>) pre.get(wert), eigen) + loesen((List<?>) post.get(wert), eigen);
                }
            }
        }
        catch (ReflectiveOperationException fehler)
        {
            throw new IllegalStateException("BBSSettings-Rueckrufe nicht pruefbar (BBS geaendert?)", fehler);
        }

        return geloest;
    }

    private static int loesen(List<?> rueckrufe, Set<Object> eigen)
    {
        if (rueckrufe == null)
        {
            return 0;
        }

        int vorher = rueckrufe.size();

        rueckrufe.removeIf((r) -> faengt(r, eigen));

        return vorher - rueckrufe.size();
    }

    /** Lambda oder Objekt, das eines der Objekte eingefangen hat (Lambda-Klassen tragen sie als Felder). */
    private static boolean faengt(Object rueckruf, Set<Object> eigen)
    {
        if (eigen.contains(rueckruf))
        {
            return true;
        }

        for (Field f : rueckruf.getClass().getDeclaredFields())
        {
            if (Modifier.isStatic(f.getModifiers()) || f.getType().isPrimitive())
            {
                continue;
            }

            try
            {
                f.setAccessible(true);

                if (eigen.contains(f.get(rueckruf)))
                {
                    return true;
                }
            }
            catch (RuntimeException | IllegalAccessException fehler)
            {
                /* Nicht lesbares Feld (Modulgrenze): dieser Rueckruf bleibt -- lieber ein Leck als ein fremder entfernt */
            }
        }

        return false;
    }
}
