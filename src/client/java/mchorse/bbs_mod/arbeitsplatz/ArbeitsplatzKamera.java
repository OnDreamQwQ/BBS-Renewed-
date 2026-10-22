package mchorse.bbs_mod.arbeitsplatz;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/**
 * Kamerazustand des Arbeitsplatz-Weltbilds fuer seinen GUI-Durchgang. ZweitKamera extrahiert nach dem Weltbild wieder
 * die Fensterkamera, der Auswahl-Durchgang (UIFilmController#renderPickingPreview) laeuft aber erst im GUI-Durchgang
 * und rechnet mit levelRenderState.cameraRenderState -- ohne Tausch pickte er gegen die Spielerkamera (2026-10-19:
 * Pick-Modelview = Akteur minus Spielerauge, Auswahlpuffer leer).
 */
public final class ArbeitsplatzKamera
{
    private final Vec3 pos;
    private final BlockPos blockPos;
    private final float xRot;
    private final float yRot;
    private final Quaternionf orientation;
    private final Matrix4f viewRotationMatrix;
    private final Matrix4f projectionMatrix;

    private ArbeitsplatzKamera(CameraRenderState c)
    {
        this.pos = c.pos;
        this.blockPos = c.blockPos;
        this.xRot = c.xRot;
        this.yRot = c.yRot;
        this.orientation = new Quaternionf(c.orientation);
        this.viewRotationMatrix = new Matrix4f(c.viewRotationMatrix);
        this.projectionMatrix = new Matrix4f(c.projectionMatrix);
    }

    /** Aus ZweitKamera, direkt nach dem Weltbild: im Arbeitsplatz-Kontext dessen Kamerazustand behalten. */
    public static void merken()
    {
        Arbeitsplatz ap = Arbeitsplaetze.aktuell();

        /* The docked camera view's pass is not the workplace's view: its pose would steer picking */
        if (ap != null && !mchorse.bbs_mod.ui.film.FilmKameraAnsicht.imDurchgang())
        {
            ap.kameraStand = new ArbeitsplatzKamera(zustand());
        }
    }

    /** Fuehrt den GUI-Durchgang des Arbeitsplatzes mit seiner Weltbild-Kamera aus; danach wieder die des Fensters. */
    static void mit(Arbeitsplatz ap, Runnable arbeit)
    {
        if (ap.kameraStand == null)
        {
            arbeit.run();

            return;
        }

        CameraRenderState c = zustand();
        ArbeitsplatzKamera fenster = new ArbeitsplatzKamera(c);

        ap.kameraStand.auf(c);

        try
        {
            arbeit.run();
        }
        finally
        {
            fenster.auf(c);
        }
    }

    private static CameraRenderState zustand()
    {
        return Minecraft.getInstance().gameRenderer.gameRenderState().levelRenderState.cameraRenderState;
    }

    private void auf(CameraRenderState c)
    {
        c.pos = this.pos;
        c.blockPos = this.blockPos;
        c.xRot = this.xRot;
        c.yRot = this.yRot;
        c.orientation.set(this.orientation);
        c.viewRotationMatrix.set(this.viewRotationMatrix);
        c.projectionMatrix.set(this.projectionMatrix);
    }
}
