package mchorse.bbs_mod.arbeitsplatz;

import com.blenderbridge.actors.ActorLeaseAccess;
import com.mojang.blaze3d.platform.InputConstants;
import mchorse.bbs_mod.graphics.window.Window;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Real device input of the leased window (FensterLeiheLogik) goes to the leasing workplace. Render thread only. */
public final class ArbeitsplatzFensterEingabe
{
    private ArbeitsplatzFensterEingabe()
    {}

    /* Input from the window's GLFW callbacks; true = taken, the vanilla handler is cancelled. */

    public static void bewegt()
    {
        Arbeitsplatz ap = ArbeitsplatzFenster.leiher();

        if (ap == null)
        {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        double faktor = ArbeitsplatzFenster.roh("framebufferWidth") / (double) Math.max(1, ArbeitsplatzFenster.roh("width"));

        ap.mausX = (int) (mc.mouseHandler.xpos() * faktor / ap.skala);
        ap.mausY = (int) (mc.mouseHandler.ypos() * faktor / ap.skala);
    }

    public static boolean maus(MouseButtonInfo info, int aktion)
    {
        Arbeitsplatz ap = ArbeitsplatzFenster.leiher();

        if (ap == null)
        {
            return false;
        }

        bewegt();
        modifikatoren(ap, info.modifiers());
        ArbeitsplatzEingabe.maus(ap, ap.mausX, ap.mausY, Window.legacyMouseButton(info.button()), aktion == InputConstants.RELEASE ? "release" : "press");

        return true;
    }

    public static boolean scrollen(double horizontal, double vertikal)
    {
        Arbeitsplatz ap = ArbeitsplatzFenster.leiher();

        if (ap == null)
        {
            return false;
        }

        Arbeitsplaetze.im(ap, () -> ActorLeaseAccess.ui(() -> ap.dashboard.mouseScrolled(ap.mausX, ap.mausY, horizontal, vertikal)));

        return true;
    }

    public static boolean taste(int aktion, KeyEvent ereignis)
    {
        Arbeitsplatz ap = ArbeitsplatzFenster.leiher();

        if (ap == null)
        {
            return false;
        }

        modifikatoren(ap, ereignis.modifiers());
        modifikatorTaste(ap, ereignis.key(), aktion != InputConstants.RELEASE);

        if (aktion == InputConstants.RELEASE)
        {
            ap.tasten.remove(ereignis.key());
        }
        else
        {
            ap.tasten.add(ereignis.key());
        }

        Arbeitsplaetze.im(ap, () -> ActorLeaseAccess.ui(() -> ap.dashboard.handleKey(ereignis.key(), ereignis.keycode(), aktion, ereignis.modifiers())));

        return true;
    }

    public static boolean zeichen(CharacterEvent ereignis)
    {
        Arbeitsplatz ap = ArbeitsplatzFenster.leiher();

        if (ap == null)
        {
            return false;
        }

        Arbeitsplaetze.im(ap, () -> ActorLeaseAccess.ui(() ->
        {
            ap.dashboard.handleTextInput((char) ereignis.codepoint());

            return true;
        }));

        return true;
    }

    /**
     * The event of a modifier key itself does not carry its own modifier (X11: the state before the press), so a held
     * Alt was false until the next click -- the viewport picks with Alt at render time and selected the bone instead
     * of the actor (measured 2026-10-20, Alt+click on the ball).
     */
    private static void modifikatorTaste(Arbeitsplatz ap, int taste, boolean gedrueckt)
    {
        if (taste == InputConstants.KEY_LALT || taste == InputConstants.KEY_RALT)
        {
            ap.alt = gedrueckt;
        }
        else if (taste == InputConstants.KEY_LCONTROL || taste == InputConstants.KEY_RCONTROL)
        {
            ap.strg = gedrueckt;
        }
        else if (taste == InputConstants.KEY_LSHIFT || taste == InputConstants.KEY_RSHIFT)
        {
            ap.umschalt = gedrueckt;
        }
    }

    private static void modifikatoren(Arbeitsplatz ap, int mods)
    {
        ap.umschalt = (mods & InputConstants.MOD_SHIFT) != 0;
        ap.strg = (mods & InputConstants.MOD_CONTROL) != 0;
        ap.alt = (mods & InputConstants.MOD_ALT) != 0;
    }
}
