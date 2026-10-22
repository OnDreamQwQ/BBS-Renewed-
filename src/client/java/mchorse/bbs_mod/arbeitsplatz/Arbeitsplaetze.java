package mchorse.bbs_mod.arbeitsplatz;

import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Alle Arbeitsplaetze des gemeinsamen Clients und der Kontext "welcher ist gerade dran".
 *
 * <p>Kontextwechsel wie Immersive Portals' Weltwechsel: waehrend Eingabe, Tick und Zeichnen eines
 * Arbeitsplatzes liefern {@code BBSModClient.getDashboard()} und {@code UIScreen.getCurrentMenu()}
 * dessen Dashboard. So muessen die ~200 Stellen, die "das" Dashboard fragen, nicht einzeln
 * umgebaut werden. Alles laeuft auf dem Render-Thread, nacheinander; ein einfaches Feld reicht.</p>
 */
public final class Arbeitsplaetze
{
    private static final Map<String, Arbeitsplatz> ALLE = new ConcurrentHashMap<>();
    /* Lazy, without initialisers: a hotswap runs no static initialiser (2026-10-20: the set stayed null, 7950 died) */
    private static java.util.Set<Arbeitsplatz> bildBegonnen;
    private static java.lang.reflect.Method bildzaehler;
    private static long bildzaehlerGesucht;

    private static Arbeitsplatz aktuell;
    /** Kontext anderer Threads (Server-Thread fuer Arbeit eines Arbeitsplatzes); ohne Eintrag gilt die Basis. */
    private static final ThreadLocal<Arbeitsplatz> FREMD = new ThreadLocal<>();
    private static int naechste = 1;
    private static boolean tickAngemeldet;

    private Arbeitsplaetze()
    {}

    /** Render-Thread. Das Dashboard entsteht AUSSERHALB jedes Kontexts (sein Konstruktor fragt evtl. getDashboard()). */
    public static Arbeitsplatz anlegen(int breite, int hoehe, int skala)
    {
        if (aktuell != null)
        {
            throw new IllegalStateException("Arbeitsplatz " + aktuell.id + " ist gerade aktiv");
        }

        if (!tickAngemeldet)
        {
            tickAngemeldet = true;
            ClientTickEvents.END_CLIENT_TICK.register((mc) -> Arbeitsplaetze.ticken());
            /* Server-Thread: Pakete und Filmwiedergaben eines Arbeitsplatzes laufen in seinem Kontext */
            mchorse.bbs_mod.network.ServerKontext.ausfuehren = (k, arbeit) -> imFremd((Arbeitsplatz) k, arbeit);
            mchorse.bbs_mod.network.ServerKontext.erfassen = Arbeitsplaetze::aktuell;
        }

        Arbeitsplatz ap = new Arbeitsplatz("ap" + naechste++, breite, hoehe, skala);

        /* Im Kontext: das Dashboard bindet seine Orbit-Kamera an ap.kamera, nicht an die des Fensters.
         * Nicht onOpen() -- das setzt die Kameraperspektive des Fensters (Minecraft-Option). */
        try
        {
            im(ap, () ->
            {
                ap.einrichten(new UIDashboard());
                ap.dashboard.getPanels().open();
                ap.dashboard.setPanel(ap.dashboard.getPanels().getPanel(mchorse.bbs_mod.ui.film.UIFilmPanel.class));
                ap.kamera.add(ap.dashboard.camera);

                return null;
            });
        }
        catch (RuntimeException fehler)
        {
            /* Der Dashboard-Konstruktor hat schon Rueckrufe angemeldet (gemessen: Anlegen vor geladener Welt) */
            if (ap.dashboard != null)
            {
                ArbeitsplatzAufraeumen.rueckrufeLoesen(ap.dashboard);
            }

            ArbeitsplatzZustand.vergessen(ap);

            throw fehler;
        }

        ALLE.put(ap.id, ap);

        return ap;
    }

    public static Arbeitsplatz schliessen(String id)
    {
        Arbeitsplatz ap = ALLE.remove(id);

        if (ap != null)
        {
            ArbeitsplatzFenster.freigeben(ap);
            ArbeitsplatzAufnahme.beenden(ap);
            im(ap, () ->
            {
                /* Nicht onClose(): das setzt die Kameraperspektive des Fensters zurueck. */
                ap.dashboard.getPanels().close();
                ap.loesteRueckrufe = ArbeitsplatzAufraeumen.rueckrufeLoesen(ap.dashboard);
                ArbeitsplatzAufraeumen.gpuFreigeben(ap.dashboard);
                mchorse.bbs_mod.ui.film.FilmKameraAnsicht.freigeben();

                return null;
            });
            ArbeitsplatzZeichner.freigeben(ap);
            ArbeitsplatzZustand.vergessen(ap);
            ArbeitsplatzBesitz.vergessen(ap);
        }

        return ap;
    }

    public static Arbeitsplatz finden(String id)
    {
        return id == null ? null : ALLE.get(id);
    }

    public static List<Arbeitsplatz> alle()
    {
        return new ArrayList<>(ALLE.values());
    }

    /**
     * Nur der Render-Thread liest das Feld, das {@link #im} setzt. Gemessen 2026-10-19: ohne diese Trennung sah der
     * Server-Thread waehrend Arbeitsplatz-Bildern in 2,2 % seiner Aufrufe die Schicht eines fremden Arbeitsplatzes.
     */
    public static Arbeitsplatz aktuell()
    {
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread() ? aktuell : FREMD.get();
    }

    /**
     * Wessen Code gilt (Schicht-Weiche): wie {@link #aktuell}, nur gehoert das verliehene Fenster auf dem Render-Thread
     * auch ausserhalb eines Kontexts seinem Leiher. Der Fensterweg vor dem Kontext (Eingabe-Hooks, Maus-Grab, Fensterbild)
     * lief sonst in der Basis: 2026-10-19 erreichte ein Alt+Klick-Fix der Session 0d876b96 das echte Fenster nicht.
     */
    public static Arbeitsplatz schichtKontext()
    {
        if (!com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread())
        {
            return FREMD.get();
        }

        return aktuell != null ? aktuell : ArbeitsplatzFenster.leiher();
    }

    /** Setzt den Kontext dieses (Nicht-Render-)Threads und gibt den vorigen zurueck (ArbeitsplatzBesitz). */
    static Arbeitsplatz fremdTauschen(Arbeitsplatz ap)
    {
        Arbeitsplatz vorher = FREMD.get();

        FREMD.set(ap);

        return vorher;
    }

    /** Arbeit eines Arbeitsplatzes auf einem anderen Thread (Server-Thread): der Kontext gilt nur fuer diesen Thread. */
    public static void imFremd(Arbeitsplatz ap, Runnable arbeit)
    {
        Arbeitsplatz vorher = FREMD.get();

        FREMD.set(ap);

        try
        {
            arbeit.run();
        }
        finally
        {
            FREMD.set(vorher);
        }
    }

    /** Das Dashboard des aktiven Arbeitsplatzes, sonst {@code sonst} (das des Fensters). */
    public static UIDashboard dashboard(UIDashboard sonst)
    {
        Arbeitsplatz ap = aktuell();

        return ap != null && ap.dashboard != null ? ap.dashboard : sonst;
    }

    public static mchorse.bbs_mod.camera.controller.CameraController kamera(mchorse.bbs_mod.camera.controller.CameraController sonst)
    {
        Arbeitsplatz ap = aktuell();

        return ap != null ? ap.kamera : sonst;
    }

    /** Die Filmtextur, die die Vorschau zeichnet: die Weltansicht des Arbeitsplatzes, sonst die des Fensters. */
    public static mchorse.bbs_mod.graphics.texture.Texture textur(mchorse.bbs_mod.graphics.texture.Texture sonst)
    {
        Arbeitsplatz ap = aktuell();

        return ap != null && ap.weltTextur != null ? ap.weltTextur : sonst;
    }

    /** Fuer Wiederherstellungen, die dem Fenster gehoeren (ZweitKamera: Hauptkamera nach dem Pass). */
    public static void ohne(Runnable arbeit)
    {
        Arbeitsplatz vorher = aktuell;

        ArbeitsplatzZustand.wechseln(vorher, null);
        aktuell = null;

        try
        {
            arbeit.run();
        }
        finally
        {
            aktuell = vorher;
            ArbeitsplatzZustand.wechseln(null, vorher);
        }
    }

    /** Fuehrt {@code arbeit} im Kontext von {@code ap} aus und stellt den vorigen wieder her. */
    public static <T> T im(Arbeitsplatz ap, Supplier<T> arbeit)
    {
        Arbeitsplatz vorher = aktuell;

        ArbeitsplatzZustand.wechseln(vorher, ap);
        aktuell = ap;

        try
        {
            return arbeit.get();
        }
        finally
        {
            aktuell = vorher;
            ArbeitsplatzZustand.wechseln(ap, vorher);
        }
    }

    private static void ticken()
    {
        for (Arbeitsplatz ap : ALLE.values())
        {
            if (ArbeitsplatzStoerung.grund(ap) != null)
            {
                continue;
            }

            /* One session's throw must not end the client for all of them (7950, 2026-10-21 00:19) */
            try
            {
                im(ap, () ->
                {
                    ap.dashboard.update();
                    /* BBSModClient ticks only the window's controller; a workplace's playback stood at tick 0 (2026-10-20) */
                    ap.kamera.update();

                    return null;
                });
            }
            catch (RuntimeException | LinkageError | StackOverflowError | AssertionError fehler)
            {
                ArbeitsplatzStoerung.anhalten(ap, "tick", fehler);
            }
        }
    }

    /** Nach der Hauptwelt (GameRendererPreviewPrePassLogik): Weltansicht je Arbeitsplatz mit Bildwunsch. */
    public static void weltZeichnen(net.minecraft.client.DeltaTracker delta)
    {
        ArbeitsplatzWelt.letzteDauerUs = -1L;

        for (Arbeitsplatz ap : ALLE.values())
        {
            if (zeichnet(ap) && ap.dashboard.getPanels().panel instanceof mchorse.bbs_mod.ui.film.UIFilmPanel)
            {
                im(ap, () ->
                {
                    /* BBSRendering starts the frame only for the window's menu: a workplace's actors kept their
                     * edited pose and never followed the playhead (2026-10-20) */
                    ArbeitsplatzMessung.anfang(ap, 0);
                    bildAnfang(ap);
                    ap.dashboard.startRenderFrame(delta.getGameTimeDeltaPartialTick(false));
                    ArbeitsplatzWelt.zeichnen(ap, delta);
                    /* The docked Camera View, with this workplace's own target and visibility
                     * (KameraAnsichtStand); it stayed black in every workplace before (2026-10-20) */
                    mchorse.bbs_mod.ui.film.FilmKameraAnsicht.zeichnen(delta);
                    ArbeitsplatzMessung.ende(ap, 0);

                    return null;
                });
            }
        }
    }

    /** Nach dem GUI-Durchgang des Fensters: offene Bildwuensche abarbeiten. */
    public static void zeichnen()
    {
        ArbeitsplatzFenster.nachziehen();
        ArbeitsplatzAufnahme.deckelHalten();

        for (Arbeitsplatz ap : ALLE.values())
        {
            if (zeichnet(ap))
            {
                ArbeitsplatzMessung.anfang(ap, 1);
                im(ap, () ->
                {
                    bildAnfang(ap);
                    ArbeitsplatzKamera.mit(ap, () -> ArbeitsplatzZeichner.zeichnen(ap));

                    return null;
                });
                ArbeitsplatzMessung.ende(ap, 1);
                ArbeitsplatzRenderDoc.ende(ap);
                /* Outside the context: inside it mainRenderTarget() is the workplace's, not the window's */
                ArbeitsplatzFenster.zeigen(ap);
                ArbeitsplatzAufnahme.bild(ap);
            }
        }

        ArbeitsplatzMessung.bild();
        Aufzeichner.bild();
        if (bildBegonnen != null)
        {
            bildBegonnen.clear();
        }
    }

    /**
     * Minecraft.renderFrame starts a frame only for the window, outside every workplace context: a layer's frame
     * counter at its HEAD (Bildzaehler, BildzaehlerMixin) stood at 0 in the workplace, and the per-frame memos keyed
     * on it kept their first answer for good (measured 2026-10-20, ap2). Each workplace's frame starts here, in its
     * context, once per frame -- as startRenderFrame and update above stand in for BBSRendering.
     */
    private static void bildAnfang(Arbeitsplatz ap)
    {
        if (bildBegonnen == null)
        {
            bildBegonnen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        }

        if (!bildBegonnen.add(ap))
        {
            return;
        }

        long jetzt = System.nanoTime();

        if (bildzaehler == null && bildzaehlerGesucht != 0L && jetzt - bildzaehlerGesucht < 1_000_000_000L)
        {
            return;
        }

        try
        {
            if (bildzaehler == null)
            {
                bildzaehlerGesucht = jetzt;
                bildzaehler = Class.forName("mchorse.bbs_mod.client.Bildzaehler").getMethod("weiter");
            }

            bildzaehler.invoke(null);
        }
        catch (ClassNotFoundException fehlt)
        {
            /* Neither base nor this workplace's layer counts frames */
        }
        catch (ReflectiveOperationException fehler)
        {
            throw new IllegalStateException("Bildzaehler.weiter im Arbeitsplatz " + ap.id, fehler);
        }
    }


    /** Drawn this frame: an image was requested, it holds the window, it is recorded or measured -- not while another measures quietly. */
    private static boolean zeichnet(Arbeitsplatz ap)
    {
        if (ArbeitsplatzMessung.ruht(ap) || ArbeitsplatzRenderDoc.ruht(ap))
        {
            return false;
        }

        return ArbeitsplatzMessung.misst(ap) || ArbeitsplatzRenderDoc.wartet(ap) || !ap.bildWuensche.isEmpty() || ap == ArbeitsplatzFenster.leiher() || ArbeitsplatzAufnahme.laeuft(ap);
    }
}
