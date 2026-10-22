package mchorse.bbs_mod.arbeitsplatz;

import com.blenderbridge.actors.ActorLeaseAccess;

/**
 * Mauseingaben an einen Arbeitsplatz -- direkt an sein Menue, nie ueber die echte Maus des
 * Fensters (die wirkt auf {@code mc.screen}). Koordinaten in Oberflaechen-Einheiten des Arbeitsplatzes.
 */
public final class ArbeitsplatzEingabe
{
    private ArbeitsplatzEingabe()
    {}

    /** aktion: klick | press | release | move. Liefert, ob das Menue den Druck angenommen hat. */
    public static boolean maus(Arbeitsplatz ap, int x, int y, int taste, String aktion)
    {
        ap.mausX = x;
        ap.mausY = y;

        /* In the workplace context: the leased window calls this without it, and zone actions that ask
         * getDashboard() then hit the window's dashboard (measured 2026-10-20: outliner "+" added nothing) */
        return Arbeitsplaetze.im(ap, () -> ActorLeaseAccess.ui(() ->
        {
            boolean genommen = false;

            if ("move".equals(aktion))
            {
                zeigerUebernehmen(ap);
            }

            if ("press".equals(aktion) || "klick".equals(aktion))
            {
                ap.maustasten |= 1 << taste;
                genommen = ap.dashboard.mouseClicked(x, y, taste);
            }

            if ("release".equals(aktion) || "klick".equals(aktion))
            {
                ap.maustasten &= ~(1 << taste);
                ap.dashboard.mouseReleased(x, y, taste);
            }

            return genommen;
        }));
    }

    /**
     * Taste mit Modifikatoren: BBS-Kuerzel lesen Strg/Shift/Alt ueber Window (im Kontext: hier), nicht aus dem
     * Ereignis -- darum werden sie fuer Druck und Loslassen gesetzt und danach geloest. mods nach 26.3 (SDL:
     * MOD_SHIFT=3, MOD_CONTROL=192, MOD_ALT=768) -- mit den GLFW-Werten 1/2/4 las KeyEvent "Strg nicht gedrueckt".
     */
    public static boolean taste(Arbeitsplatz ap, int code, boolean strg, boolean umschalt, boolean alt)
    {
        int mods = (umschalt ? com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT : 0)
            | (strg ? com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL : 0) | (alt ? com.mojang.blaze3d.platform.InputConstants.MOD_ALT : 0);

        /* Modifiers go down and up as keys of their own like on real hardware: keycaps and combos that watch them */
        int[] halter = {strg ? com.mojang.blaze3d.platform.InputConstants.KEY_LCONTROL : -1,
            umschalt ? com.mojang.blaze3d.platform.InputConstants.KEY_LSHIFT : -1, alt ? com.mojang.blaze3d.platform.InputConstants.KEY_LALT : -1};

        ap.strg = strg;
        ap.umschalt = umschalt;
        ap.alt = alt;

        try
        {
            return ActorLeaseAccess.ui(() ->
            {
                int gedrueckt = 0;

                zeigerUebernehmen(ap);

                for (int h : halter)
                {
                    if (h >= 0)
                    {
                        gedrueckt |= h == halter[0] ? com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL : h == halter[1] ? com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT : com.mojang.blaze3d.platform.InputConstants.MOD_ALT;
                        ap.tasten.add(h);
                        ap.dashboard.handleKey(h, 0, com.mojang.blaze3d.platform.InputConstants.PRESS, gedrueckt);
                    }
                }

                ap.tasten.add(code);

                boolean genommen = ap.dashboard.handleKey(code, 0, com.mojang.blaze3d.platform.InputConstants.PRESS, mods);

                ap.dashboard.handleKey(code, 0, com.mojang.blaze3d.platform.InputConstants.RELEASE, mods);
                ap.tasten.remove(code);

                for (int i = halter.length - 1; i >= 0; i--)
                {
                    if (halter[i] >= 0)
                    {
                        ap.tasten.remove(halter[i]);
                        ap.dashboard.handleKey(halter[i], 0, com.mojang.blaze3d.platform.InputConstants.RELEASE, mods);
                    }
                }

                return genommen;
            });
        }
        finally
        {
            ap.tasten.remove(code);

            for (int h : halter)
            {
                ap.tasten.remove(h);
            }

            ap.strg = false;
            ap.umschalt = false;
            ap.alt = false;
        }
    }

    /**
     * The menu context learns the pointer only when the workplace renders, so a key right after a move hit the
     * old spot: Ctrl+Shift+V over the viewport opened the dope sheet's presets (measured 2026-10-20).
     */
    private static void zeigerUebernehmen(Arbeitsplatz ap)
    {
        if (ap.mausX >= 0 && ap.dashboard.context != null)
        {
            ap.dashboard.context.setMouse(ap.mausX, ap.mausY);
        }
    }

    /** Text an das fokussierte Feld des Arbeitsplatzes. Liefert, ob danach ein Feld fokussiert ist. */
    public static boolean text(Arbeitsplatz ap, String text)
    {
        return Arbeitsplaetze.im(ap, () -> ActorLeaseAccess.ui(() ->
        {
            for (int i = 0; i < text.length(); i++)
            {
                ap.dashboard.handleTextInput(text.charAt(i));
            }

            return ap.dashboard.context != null && ap.dashboard.context.isFocused();
        }));
    }
}
