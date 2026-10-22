package mchorse.bbs_mod.arbeitsplatz;

import net.minecraft.client.Minecraft;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import com.mojang.blaze3d.platform.InputConstants;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.utils.keys.LegacyKeyboardKeys;

/**
 * Device input for the leased window without an OS device: events enter where GLFW delivers them (MouseHandler,
 * KeyboardHandler -- like Fabric's client gametest input), so vanilla handlers, input mixins and the lease hooks all
 * run, outside any workplace context, on the leaser's layer (Arbeitsplaetze.schichtKontext). The shared client is a
 * Wayland window on the owner's seat: xdotool/XTest there would move the owner's pointer, so such tests went to Xvfb probes.
 * Render thread only.
 */
public final class ArbeitsplatzGeraet
{
    private ArbeitsplatzGeraet()
    {}

    /**
     * @param art move | press | release | click | scroll | key | text
     * @param x workplace GUI coordinates (as bbs_workplace_input), converted to window coordinates
     * @param knopf GLFW button, as taste and mods GLFW values (bridge contract): 26.3 runs on SDL3 and takes SDL
     *     scancodes, buttons from 1 and its own modifier bits -- passed raw, Escape (256) reached no handler (2026-10-20)
     * @return null when delivered, otherwise why not
     */
    public static String senden(Arbeitsplatz ap, String art, double x, double y, int knopf, int taste, int mods, double rad, String text)
    {
        if (ArbeitsplatzFenster.leiher() != ap)
        {
            return "device input needs the window: tat=fenster first (the window would otherwise take it as the base)";
        }

        Minecraft mc = Minecraft.getInstance();
        long fenster = mc.getWindow().handle();
        double faktor = ArbeitsplatzFenster.roh("framebufferWidth") / (double) Math.max(1, ArbeitsplatzFenster.roh("width"));
        double fx = x * ap.skala / faktor;
        double fy = y * ap.skala / faktor;

        knopf = Window.nativeMouseButton(knopf);
        taste = LegacyKeyboardKeys.fromGlfw(taste);
        mods = sdlMods(mods);

        switch (art)
        {
            case "move" -> bewegen(mc, fenster, fx, fy);
            case "press", "release" ->
            {
                bewegen(mc, fenster, fx, fy);
                mc.mouseHandler.onButton(fenster, new MouseButtonInfo(knopf, mods), "press".equals(art) ? InputConstants.PRESS : InputConstants.RELEASE);
            }
            case "click" ->
            {
                bewegen(mc, fenster, fx, fy);
                mc.mouseHandler.onButton(fenster, new MouseButtonInfo(knopf, mods), InputConstants.PRESS);
                mc.mouseHandler.onButton(fenster, new MouseButtonInfo(knopf, mods), InputConstants.RELEASE);
            }
            case "scroll" ->
            {
                bewegen(mc, fenster, fx, fy);
                mc.mouseHandler.onScroll(fenster, 0D, rad);
            }
            case "key" ->
            {
                int code = 0;

                mc.keyboardHandler.keyPress(fenster, InputConstants.PRESS, new KeyEvent(taste, code, mods));
                mc.keyboardHandler.keyPress(fenster, InputConstants.RELEASE, new KeyEvent(taste, code, mods));
            }
            case "text" -> text.codePoints().forEach((c) -> mc.keyboardHandler.charTyped(fenster, new CharacterEvent(c)));
            default ->
            {
                return "art=move|press|release|click|scroll|key|text";
            }
        }

        return null;
    }

    private static int sdlMods(int glfw)
    {
        int[] bits = {InputConstants.MOD_SHIFT, InputConstants.MOD_CONTROL, InputConstants.MOD_ALT, InputConstants.MOD_SUPER,
            InputConstants.MOD_CAPS_LOCK, InputConstants.MOD_NUM_LOCK};
        int mods = 0;

        for (int i = 0; i < bits.length; i++)
        {
            if ((glfw & (1 << i)) != 0)
            {
                mods |= bits[i];
            }
        }

        return mods;
    }

    private static void bewegen(Minecraft mc, long fenster, double fx, double fy)
    {
        mc.mouseHandler.onMove(fenster, fx, fy, fx - mc.mouseHandler.xpos(), fy - mc.mouseHandler.ypos());
    }
}
