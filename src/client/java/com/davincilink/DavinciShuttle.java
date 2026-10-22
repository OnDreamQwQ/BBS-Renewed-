package com.davincilink;

import mchorse.bbs_mod.camera.controller.RunnerCameraController;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.actions.ActionState;

/** Resolve-only transport state lives outside classes already loaded by the owner's game. */
public final class DavinciShuttle
{
    private static UIFilmPanel owner;
    private static Film film;
    private static DavinciShuttleClock clock;

    private DavinciShuttle() {}

    static boolean command(UIFilmPanel panel, int key)
    {
        if (panel.getData() == null) return false;
        long now = System.nanoTime();

        if (!active(panel))
        {
            boolean wasRunning = panel.isRunning();
            double position = panel.getCursor(0F);
            if (wasRunning) panel.togglePlayback();
            owner = panel;
            film = panel.getData();
            clock = new DavinciShuttleClock(position, now);

            if (wasRunning) clock.rate(1D, now);
        }

        clock.press(key, now);

        return clock.rate() != 0D;
    }

    public static boolean active(UIFilmPanel panel)
    {
        return clock != null && owner == panel && film == panel.getData()
            && clock.rate() != 0D && !panel.isRunning();
    }

    /** The server must follow this signed clock instead of advancing its own forward player. */
    public static void pauseActions(UIFilmPanel panel)
    {
        if (active(panel)) panel.notifyServer(ActionState.PAUSE);
    }

    public static boolean tick(UIFilmPanel panel)
    {
        boolean driven = update(panel);
        if (driven) pauseActions(panel);

        return driven;
    }

    /** Set the runner directly: a playback frame must not issue an editor SEEK/server rewind. */
    public static boolean update(UIFilmPanel panel)
    {
        if (!active(panel)) return false;

        RunnerCameraController runner = panel.getRunner();
        int end = panel.getData().camera.calculateDuration();
        double tick = clock.position(System.nanoTime());

        runner.setCursor((float) Math.max(0D, Math.min(end, tick)));

        if (tick <= 0D && clock.rate() < 0D || tick >= end && clock.rate() > 0D)
        {
            panel.notifyServer(ActionState.PAUSE);
            stopped(panel);
        }

        return true;
    }

    static void stop(UIFilmPanel panel)
    {
        if (owner == panel && clock != null && film == panel.getData())
        {
            panel.getRunner().setCursor((float) Math.max(0D,
                Math.min(panel.getData().camera.calculateDuration(), clock.position(System.nanoTime()))));
            panel.notifyServer(ActionState.PAUSE);
        }
        stopped(panel);
    }

    public static void stopped(UIFilmPanel panel)
    {
        if (owner != panel) return;

        clock = null;
        owner = null;
        film = null;
    }
}
