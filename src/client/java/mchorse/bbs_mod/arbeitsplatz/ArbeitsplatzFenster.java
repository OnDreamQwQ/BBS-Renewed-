package mchorse.bbs_mod.arbeitsplatz;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;

/**
 * Window lease: one workplace takes over the shared client's window. The window shows the workplace's surface every
 * frame and real device events (OS input, xdotool/XTest on the client's display) go to its dashboard instead of
 * {@code mc.screen}. For tests that need real input or an exclusive window (ausnahmen.log 2026-10-19: tempo test with
 * xdotool, Resolve tab with XTest). Render thread only.
 */
public final class ArbeitsplatzFenster
{
    private static Arbeitsplatz leiher;
    private static int[] vorher;
    /** The window's own film video size (width, height), switched off while leased. */
    private static int[] basisVideo;

    private ArbeitsplatzFenster()
    {}

    public static Arbeitsplatz leiher()
    {
        return leiher;
    }

    /** Returns null on success, otherwise why not. The workplace takes the window's size while it holds it. */
    public static String leihen(Arbeitsplatz ap)
    {
        if (leiher != null && leiher != ap)
        {
            return "window is leased by " + leiher.id;
        }

        if (leiher == null)
        {
            vorher = new int[] {ap.breite, ap.hoehe, ap.skala};
            leiher = ap;
        }

        /* In a world without a screen the mouse is grabbed and reports relative motion */
        Minecraft.getInstance().mouseHandler.releaseMouse();
        nachziehen();

        return null;
    }

    public static void freigeben(Arbeitsplatz ap)
    {
        if (leiher != ap)
        {
            return;
        }

        leiher = null;
        groesse(ap, vorher[0], vorher[1], vorher[2]);

        if (basisVideo != null)
        {
            int[] video = basisVideo;

            /* The window's state: the route that releases runs in the workplace's context */
            Arbeitsplaetze.ohne(() -> mchorse.bbs_mod.client.BBSRendering.setCustomSize(true, video[0], video[1]));
            basisVideo = null;
        }
    }

    /** Each frame before the workplace pass: follow a resized window. */
    static void nachziehen()
    {
        if (leiher == null)
        {
            return;
        }

        /* In video size mode the window presents the film buffer and the leased surface never shows
         * (2026-10-19: base context at 1932x750, the window showed the world) */
        Arbeitsplaetze.ohne(() ->
        {
            if (mchorse.bbs_mod.client.BBSRendering.isCustomSize())
            {
                basisVideo = new int[] {feld(mchorse.bbs_mod.client.BBSRendering.class, null, "width"), feld(mchorse.bbs_mod.client.BBSRendering.class, null, "height")};
                mchorse.bbs_mod.client.BBSRendering.setCustomSize(false);
            }
        });

        int breite = roh("framebufferWidth");
        int hoehe = roh("framebufferHeight");
        int skala = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());

        /* The editor needs room: a small window gets a finer scale instead of a broken layout (negative viewport) */
        while (skala > 1 && (breite / skala < 960 || hoehe / skala < 540))
        {
            skala--;
        }

        if (leiher.breite != breite || leiher.hoehe != hoehe || leiher.skala != skala)
        {
            groesse(leiher, breite, hoehe, skala);
        }
    }

    private static void groesse(Arbeitsplatz ap, int breite, int hoehe, int skala)
    {
        ap.breite = breite;
        ap.hoehe = hoehe;
        ap.skala = Math.max(1, skala);

        if (ap.ziel != null)
        {
            ap.ziel.destroyBuffers();
            ap.ziel = null;
        }

        Arbeitsplaetze.im(ap, () ->
        {
            ap.dashboard.resize(ap.guiBreite(), ap.guiHoehe());

            return null;
        });
    }

    /** After the workplace pass (window GUI already drawn): its surface replaces the window's. */
    static void zeigen(Arbeitsplatz ap)
    {
        if (ap != leiher || ap.ziel == null)
        {
            return;
        }

        /* The field, not mainRenderTarget(): that getter is redirected to the film buffer while the editor previews */
        com.mojang.blaze3d.pipeline.RenderTarget haupt = (com.mojang.blaze3d.pipeline.RenderTarget) com.afrobama.bbstools.client.blender.MixinBruecke
            .feldLesen(Minecraft.getInstance().gameRenderer, "mainRenderTarget");

        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(ap.ziel.getColorTexture(), haupt.getColorTexture(),
            0, 0, 0, 0, 0, Math.min(ap.breite, haupt.width), Math.min(ap.hoehe, haupt.height));
    }

    /**
     * The window's real size. Its getters are not: WindowMixin reports the video size while the film editor may
     * replace the framebuffer, and following that grew the lease every frame until the target overflowed
     * (2026-10-19: "Window 34624x1084 size out of bounds").
     */
    static int roh(String name)
    {
        return feld(com.mojang.blaze3d.platform.Window.class, Minecraft.getInstance().getWindow(), name);
    }

    private static int feld(Class<?> klasse, Object objekt, String name)
    {
        try
        {
            var f = klasse.getDeclaredField(name);

            f.setAccessible(true);

            return f.getInt(objekt);
        }
        catch (ReflectiveOperationException fehler)
        {
            throw new IllegalStateException("Cannot read " + klasse.getSimpleName() + "." + name, fehler);
        }
    }
}
