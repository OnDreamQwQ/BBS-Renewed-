package mchorse.bbs_mod.network;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Traegt den Arbeitsplatz einer Client-Anfrage auf den Server-Thread (gemeinsamer Client), damit geschichteter
 * Server-Code dort die Fassung der Session nimmt, die ihn ausgeloest hat.
 *
 * <p>Der integrierte Server serialisiert auch lokal (LocalChannel mit encoder/decoder, gemessen 2026-10-19), Paket-
 * Objekte kommen also nicht an. Der Client legt darum beim Senden jedes BBS-Pakets dessen Kontext in eine Schlange je
 * Kanal; der Server nimmt beim Empfang den naechsten Eintrag desselben Kanals -- die Verbindung haelt die Reihenfolge.
 * Ohne Arbeitsplaetze (normales Spiel, dedizierter Server) ist nichts angeschlossen und alles laeuft wie bisher.</p>
 */
public final class ServerKontext
{
    private static final int GRENZE = 4096;
    private static final Map<String, Deque<Object>> SCHLANGEN = new HashMap<>();
    private static final Object KEINER = new Object();

    /** Vom Client gesetzt, sobald es Arbeitsplaetze gibt: Kontext des aufrufenden Threads, null = Basis. */
    public static volatile Supplier<Object> erfassen;
    /** Vom Client gesetzt: Arbeit im Kontext {@code k} auf dem aufrufenden Thread. */
    public static volatile BiConsumer<Object, Runnable> ausfuehren = (k, arbeit) -> arbeit.run();

    private ServerKontext()
    {}

    /** Client: eintragen und senden unter einer Sperre, damit Schlange und Verbindung dieselbe Reihenfolge haben. */
    public static void senden(ServerNetwork.BufPayload payload, Consumer<ServerNetwork.BufPayload> senden)
    {
        Supplier<Object> e = erfassen;

        if (e == null)
        {
            senden.accept(payload);

            return;
        }

        synchronized (SCHLANGEN)
        {
            Deque<Object> schlange = SCHLANGEN.computeIfAbsent(payload.id().id().toString(), (k) -> new ArrayDeque<>());
            Object k = e.get();

            if (schlange.size() < GRENZE)
            {
                schlange.addLast(k == null ? KEINER : k);
            }

            senden.accept(payload);
        }
    }

    /** Server: den Handler eines BBS-Pakets im Kontext seines Absenders ausfuehren. */
    public static void empfangen(ServerNetwork.BufPayload payload, Runnable handler)
    {
        Object k = null;

        if (erfassen != null)
        {
            synchronized (SCHLANGEN)
            {
                Deque<Object> schlange = SCHLANGEN.get(payload.id().id().toString());

                k = schlange == null ? null : schlange.pollFirst();
            }
        }

        if (k == null || k == KEINER)
        {
            handler.run();
        }
        else
        {
            ausfuehren.accept(k, handler);
        }
    }

    /** Kontext des aufrufenden Threads festhalten -- fuer Arbeit, die ueber viele Ticks laeuft (ActionPlayer). */
    public static Object jetzt()
    {
        Supplier<Object> e = erfassen;

        return e == null ? null : e.get();
    }

    /** {@code arbeit} im festgehaltenen Kontext ausfuehren. */
    public static <T> T in(Object k, Supplier<T> arbeit)
    {
        if (k == null)
        {
            return arbeit.get();
        }

        Object[] ergebnis = new Object[1];

        ausfuehren.accept(k, () -> ergebnis[0] = arbeit.get());

        @SuppressWarnings("unchecked")
        T t = (T) ergebnis[0];

        return t;
    }
}
