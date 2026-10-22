package mchorse.bbs_mod.arbeitsplatz;

import com.mojang.blaze3d.pipeline.TextureTarget;
import mchorse.bbs_mod.camera.controller.CameraController;
import mchorse.bbs_mod.graphics.texture.Texture;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.framework.UIRenderingContext;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Ein Agenten-Arbeitsplatz im gemeinsamen Client: eigenes Dashboard, eigene Kamera, eigene Groesse,
 * eigene Renderziele. Nicht {@code mc.screen} -- Eingaben kommen ueber die Steuerschicht, gezeichnet
 * wird nur auf Anfrage (wie Unreals nicht-realtime Viewports, Godots UPDATE_ONCE).
 */
public class Arbeitsplatz
{
    public final String id;
    /** Im Kontext dieses Arbeitsplatzes erzeugt, damit seine Kamera an {@link #kamera} haengt. */
    public UIDashboard dashboard;
    public final UIRenderingContext kontext = new UIRenderingContext(null);
    /** Liefert {@code BBSModClient.getCameraController()} im Kontext; die Fensterkamera bleibt unberuehrt. */
    public final CameraController kamera = new CameraController();
    /** Groesse in echten Pixeln; die Oberflaeche ist breite/skala x hoehe/skala Einheiten gross. */
    /** Not final: a window lease (ArbeitsplatzFenster) gives the workplace the window's size. */
    public int breite;
    public int hoehe;
    public int skala;

    /** Codestand (Schicht) dieses Arbeitsplatzes; null = Basis des gemeinsamen Clients. */
    public volatile String schicht;
    /** Kamerazustand des letzten Weltbilds, fuer Picking im GUI-Durchgang (ArbeitsplatzKamera). */
    ArbeitsplatzKamera kameraStand;

    public int mausX = -1;
    public int mausY = -1;

    /** Eingabezustand, den Window im Kontext statt der echten Geraete liefert (ArbeitsplatzEingabe setzt ihn). */
    public volatile boolean strg;
    public volatile boolean umschalt;
    public volatile boolean alt;
    public volatile int maustasten;
    public final java.util.Set<Integer> tasten = java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** Eigene Zwischenablage: die des Systems teilen sich alle Arbeitsplaetze und der Nutzer. */
    public volatile String zwischenablage = "";
    /** Pose {x, y, z, gier, neigung} des letzten Weltdurchgangs; der Oberflaechen-Durchgang zeichnet von hier. */
    double[] pose;
    /** Beim Schliessen geloeste Rueckrufe an BBSSettings (Messwert, siehe ArbeitsplatzAufraeumen). */
    public int loesteRueckrufe;

    /** Render-Thread, erst beim ersten Bild angelegt: Oberflaeche, Welt, Welt als BBS-Textur. */
    TextureTarget ziel;
    TextureTarget welt;
    Texture weltTextur;
    final List<Wunsch> bildWuensche = new ArrayList<>();

    record Wunsch(Path datei, CompletableFuture<String> antwort)
    {}

    Arbeitsplatz(String id, int breite, int hoehe, int skala)
    {
        this.id = id;
        this.breite = breite;
        this.hoehe = hoehe;
        this.skala = skala;
    }

    void einrichten(UIDashboard dashboard)
    {
        this.dashboard = dashboard;
        this.dashboard.context.setup(this.kontext);
        this.dashboard.resize(this.guiBreite(), this.guiHoehe());
    }

    /** Render-Thread. Das Bild entsteht im naechsten Bild des Fensters. */
    public CompletableFuture<String> bildAnfordern(Path datei)
    {
        CompletableFuture<String> antwort = new CompletableFuture<>();

        this.bildWuensche.add(new Wunsch(datei, antwort));

        return antwort;
    }

    public int guiBreite()
    {
        return this.breite / this.skala;
    }

    public int guiHoehe()
    {
        return this.hoehe / this.skala;
    }
}
