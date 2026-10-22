package com.afrobama.blendertransform;

import mchorse.bbs_mod.arbeitsplatz.ArbeitsplatzFensterEingabe;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;

/** Window lease input from MouseMixin/KeyboardMixin: true = the leasing workplace took the event. */
public final class FensterLeiheLogik
{
    private FensterLeiheLogik()
    {}

    public static boolean maus(MouseButtonInfo info, int aktion)
    {
        return ArbeitsplatzFensterEingabe.maus(info, aktion);
    }

    public static boolean greifen()
    {
        return mchorse.bbs_mod.arbeitsplatz.ArbeitsplatzFenster.leiher() != null;
    }

    public static void bewegt()
    {
        ArbeitsplatzFensterEingabe.bewegt();
    }

    public static boolean scrollen(double horizontal, double vertikal)
    {
        return ArbeitsplatzFensterEingabe.scrollen(horizontal, vertikal);
    }

    public static boolean taste(int aktion, KeyEvent ereignis)
    {
        return ArbeitsplatzFensterEingabe.taste(aktion, ereignis);
    }

    public static boolean zeichen(CharacterEvent ereignis)
    {
        return ArbeitsplatzFensterEingabe.zeichen(ereignis);
    }
}
