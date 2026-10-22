package mchorse.bbs_mod.arbeitsplatz;

import mchorse.bbs_mod.graphics.GpuReadback;
import net.minecraft.client.Minecraft;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/**
 * Screen recording of one workplace: its surface goes to ffmpeg every frame, without a display of its own. Probes ran
 * a second client on Xvfb for tutorial videos only to grab its window (2026-10-20, user: no extra clients).
 * Constant frame rate from wall clock like a screen recorder: a frame fills every output slot that started before the
 * next frame was drawn (duplicates when the client draws slower, drops when faster). While a recording runs the
 * shared client's AFK frame cap (10 fps on the stage) is held off. Render thread only.
 */
public final class ArbeitsplatzAufnahme
{
    private static final Map<Arbeitsplatz, ArbeitsplatzAufnahme> LAUFEND = new HashMap<>();
    /** Ended by itself (resize, write error): the next end call reports it. */
    private static final Map<Arbeitsplatz, ArbeitsplatzAufnahme> ABGEBROCHEN = new HashMap<>();

    private final ArbeitsplatzAufnahmeSchreiber schreiber;
    private final Path datei;
    private final int fps;
    private final int breite;
    private final int hoehe;
    private final long beginnNs = System.nanoTime();
    private final Deque<Object[]> offen = new ArrayDeque<>();
    private long gezeichnet;
    private long verworfen;
    private String fehler;
    private long endeNs;

    private ArbeitsplatzAufnahme(ArbeitsplatzAufnahmeSchreiber schreiber, Path datei, int fps, int breite, int hoehe)
    {
        this.schreiber = schreiber;
        this.datei = datei;
        this.fps = fps;
        this.breite = breite;
        this.hoehe = hoehe;
    }

    public static boolean laeuft(Arbeitsplatz ap)
    {
        return LAUFEND.containsKey(ap);
    }

    /** Returns null on success, otherwise why not. Size is fixed for the recording: resizing ends it. */
    public static String starten(Arbeitsplatz ap, Path datei, int fps) throws IOException
    {
        if (LAUFEND.containsKey(ap))
        {
            return "already recording to " + LAUFEND.get(ap).datei;
        }

        if (fps < 1 || fps > 120)
        {
            return "fps must be 1..120";
        }

        datei.toAbsolutePath().getParent().toFile().mkdirs();

        LAUFEND.put(ap, new ArbeitsplatzAufnahme(new ArbeitsplatzAufnahmeSchreiber(datei, ap.breite, ap.hoehe, fps), datei, fps, ap.breite, ap.hoehe));

        return null;
    }

    /** Render thread: stops feeding ffmpeg. Then {@link #ergebnis} off the render thread waits for the file. */
    public static ArbeitsplatzAufnahme beenden(Arbeitsplatz ap)
    {
        ArbeitsplatzAufnahme a = LAUFEND.remove(ap);

        if (a == null)
        {
            return ABGEBROCHEN.remove(ap);
        }

        a.schliessen();

        return a;
    }

    /** Each frame after the workplace pass. */
    static void bild(Arbeitsplatz ap)
    {
        ArbeitsplatzAufnahme a = LAUFEND.get(ap);

        if (a == null)
        {
            return;
        }

        if (ap.ziel == null || ap.breite != a.breite || ap.hoehe != a.hoehe)
        {
            a.fehler = "workplace size changed to " + ap.breite + "x" + ap.hoehe + ", recording ended";
            LAUFEND.remove(ap);
            ABGEBROCHEN.put(ap, a);
            a.schliessen();

            return;
        }

        try
        {
            a.abholen(false);
            a.offen.addLast(new Object[] {GpuReadback.requestRaw(ap.ziel.getColorTexture(), new GpuReadback.Region(0, 0, a.breite, a.hoehe)), System.nanoTime()});
            a.gezeichnet++;

            if (a.offen.size() > 3)
            {
                a.abholen(true);
            }
        }
        catch (RuntimeException e)
        {
            a.fehler = String.valueOf(e);
            LAUFEND.remove(ap);
            ABGEBROCHEN.put(ap, a);
            a.schliessen();
        }
    }

    /** While any recording runs: no AFK frame cap (the stage client gets no real input and drops to 10 fps). */
    static void deckelHalten()
    {
        if (!LAUFEND.isEmpty())
        {
            Minecraft.getInstance().getFramerateLimitTracker().onInputReceived();
        }
    }

    /** Hands finished readbacks over in order; each fills the output slots up to its draw time. */
    private void abholen(boolean warten)
    {
        while (!this.offen.isEmpty())
        {
            Object[] eintrag = this.offen.peekFirst();
            GpuReadback.Request anfrage = (GpuReadback.Request) eintrag[0];
            GpuReadback.Raw roh = warten ? anfrage.await() : anfrage.poll();

            if (roh == null)
            {
                return;
            }

            this.offen.removeFirst();

            try (anfrage; roh)
            {
                long bis = ((long) eintrag[1] - this.beginnNs) * this.fps / 1_000_000_000L + 1L;

                this.verworfen += this.schreiber.abgeben(roh.data(), bis) ? 0 : 1;
            }
        }
    }

    private void schliessen()
    {
        try
        {
            this.abholen(true);
        }
        catch (RuntimeException e)
        {
            this.fehler = this.fehler == null ? String.valueOf(e) : this.fehler;
        }

        this.schreiber.beenden();

        this.endeNs = System.nanoTime();
    }

    /** Waits for ffmpeg to finish the file (not on the render thread: encoding the tail takes a moment). */
    public String ergebnis() throws InterruptedException
    {
        String schreibFehler = this.schreiber.warten();
        String fehler = this.fehler != null ? this.fehler : schreibFehler;
        double sekunden = (this.endeNs - this.beginnNs) / 1e9D;
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();

        o.addProperty("ok", fehler == null);
        o.addProperty("datei", this.datei.toAbsolutePath().toString());
        o.addProperty("sekunden", Math.round(sekunden * 100D) / 100D);
        o.addProperty("bilder", this.schreiber.geschrieben());
        o.addProperty("gezeichnet", this.gezeichnet);
        o.addProperty("verworfen", this.verworfen);
        o.addProperty("encoder", this.schreiber.encoderName());
        o.addProperty("zeichenFps", Math.round(this.gezeichnet / Math.max(sekunden, 0.001D) * 10D) / 10D);

        if (fehler != null)
        {
            o.addProperty("fehler", fehler);
        }

        return o.toString();
    }
}
