package mchorse.bbs_mod.arbeitsplatz;

import com.mojang.blaze3d.pipeline.TextureTarget;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.client.BBSRendering;
import mchorse.bbs_mod.graphics.ExportBlit;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.graphics.texture.TextureFormat;
import net.minecraft.client.DeltaTracker;
import org.joml.Vector3d;
import org.lwjgl.opengl.GL11;

/**
 * Die Weltansicht eines Arbeitsplatzes: ein {@code ZweitKamera}-Durchgang aus seiner Kamera in sein
 * eigenes Ziel, danach in eine BBS-Textur kopiert -- wie {@code BBSRendering.fuellen} es fuer das
 * Fenster tut. Laeuft im Kontext des Arbeitsplatzes, damit der Durchgang dessen Film zeichnet.
 */
final class ArbeitsplatzWelt
{
    /** Dauer des letzten Weltdurchgangs in Mikrosekunden (Messwert fuer die Bildantwort). */
    static long letzteDauerUs;

    private ArbeitsplatzWelt()
    {}

    static void zeichnen(Arbeitsplatz ap, DeltaTracker delta)
    {
        long start = System.nanoTime();
        CameraController regler = ap.kamera;

        letzteDauerUs = -1L;

        regler.setup(regler.camera, delta.getGameTimeDeltaPartialTick(false));

        if (regler.getCurrent() == null)
        {
            return;
        }

        int b = BBSRendering.getVideoWidth();
        int h = BBSRendering.getVideoHeight();

        if (ap.welt == null || ap.welt.width != b || ap.welt.height != h)
        {
            if (ap.welt != null)
            {
                ap.welt.destroyBuffers();
            }

            ap.welt = new TextureTarget("bbs-arbeitsplatz-welt-" + ap.id, b, h,
                com.mojang.renderpearl.api.GpuFormat.RGBA8_UNORM, com.mojang.renderpearl.api.GpuFormat.D32_FLOAT);
        }

        Vector3d pos = regler.getPosition();
        double[] pose = {pos.x, pos.y, pos.z, regler.getYaw(), regler.getPitch()};

        ap.pose = pose;

        com.afrobama.blendertransform.ZweitKamera.zeichnen(delta, ap.welt, pose, (float) regler.getFOV());

        if (ap.weltTextur == null)
        {
            ap.weltTextur = new Texture();
            ap.weltTextur.setFormat(TextureFormat.RGBA_U8);
            ap.weltTextur.setFilter(GL11.GL_NEAREST);
        }

        if (ap.weltTextur.width != b || ap.weltTextur.height != h)
        {
            ap.weltTextur.setSize(b, h);
        }

        ExportBlit.blit(ap.welt.getColorTextureView(), ap.weltTextur.attachmentView());
        letzteDauerUs = (System.nanoTime() - start) / 1000L;
    }
}
