package mchorse.bbs_mod.arbeitsplatz;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.lang.management.MemoryUsage;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Continuous recorder of the shared client, to look back later at spikes and slow minutes. Frames longer than a
 * threshold get stack samples of the render thread while they hang (watchdog pattern of BlockCanary/ANR-WatchDog);
 * every minute writes one summary line. Not JFR: on this JBR, JFR disables enhanced class redefinition (hotswap).
 * Active only with -Dbbs.aufzeichnung=DIR; writes DIR/YYYY-MM-DD.jsonl and keeps seven days.
 */
public final class Aufzeichner
{
    private static final String ORDNER = System.getProperty("bbs.aufzeichnung");
    private static final long MIN_SCHWELLE_NS = 50_000_000L;
    private static final long START_SCHWELLE_NS = 250_000_000L;
    private static final long PROBE_MS = 5L;
    /** Kept frames: the top three plus own (non-JDK) frames below them */
    private static final int STAPEL_TIEFE = 11;
    private static final int SPITZEN_JE_MINUTE = 20;

    private static final Object SPERRE = new Object();
    private static long[] dauern = new long[8192];
    private static int anzahl;
    private static volatile long letztesBildNs;
    private static volatile long bildNummer;
    private static volatile long schwelleNs = START_SCHWELLE_NS;
    private static volatile Thread zeichenFaden;
    private static Thread waechter;

    private Aufzeichner()
    {}

    /** Once per frame on the render thread (Arbeitsplaetze.zeichnen) */
    public static void bild()
    {
        if (ORDNER == null)
        {
            return;
        }

        long jetzt = System.nanoTime();

        if (waechter == null)
        {
            zeichenFaden = Thread.currentThread();
            letztesBildNs = jetzt;
            waechter = new Thread(Aufzeichner::wachen, "BBS-Aufzeichner");
            waechter.setDaemon(true);
            waechter.start();

            return;
        }

        synchronized (SPERRE)
        {
            if (anzahl == dauern.length)
            {
                dauern = Arrays.copyOf(dauern, anzahl * 2);
            }

            dauern[anzahl++] = jetzt - letztesBildNs;
        }

        letztesBildNs = jetzt;
        bildNummer++;
    }

    private static void wachen()
    {
        long minute = System.currentTimeMillis() / 60_000L;
        int spitzen = 0;
        int gemeldet = 0;
        long[] gc = gcStand();

        while (true)
        {
            try
            {
                Thread.sleep(PROBE_MS);

                long nummer = bildNummer;

                if (System.nanoTime() - letztesBildNs > schwelleNs)
                {
                    spitzen++;
                    String zeile = spitzeVerfolgen(nummer, gemeldet < SPITZEN_JE_MINUTE);

                    if (zeile != null)
                    {
                        gemeldet++;
                        AufzeichnerDatei.schreiben(ORDNER, zeile);
                    }
                }

                long jetztMinute = System.currentTimeMillis() / 60_000L;

                if (jetztMinute != minute)
                {
                    gc = minuteSchreiben(spitzen, gc);
                    minute = jetztMinute;
                    spitzen = 0;
                    gemeldet = 0;
                }
            }
            catch (Throwable e)
            {
                /* The recorder must never take the game down; it keeps going with the next sample */
            }
        }
    }

    /** Samples the render thread until frame {@code nummer} ends; null when only counted */
    private static String spitzeVerfolgen(long nummer, boolean proben) throws InterruptedException
    {
        long anfang = letztesBildNs;
        Map<String, Integer> stapel = new HashMap<>();
        int n = 0;

        while (bildNummer == nummer)
        {
            if (proben)
            {
                stapel.merge(stapelText(zeichenFaden.getStackTrace()), 1, Integer::sum);
                n++;
            }

            Thread.sleep(PROBE_MS);
        }

        if (!proben)
        {
            return null;
        }

        long ms = (letztesBildNs - anfang) / 1_000_000L;
        StringBuilder text = new StringBuilder("{\"typ\":\"spitze\",\"t\":" + System.currentTimeMillis() / 1000L + ",\"ms\":" + ms
            + ",\"schwelle_ms\":" + schwelleNs / 1_000_000L + ",\"proben\":" + n + ",\"arbeitsplaetze\":" + Arbeitsplaetze.alle().size() + ",\"stapel\":[");
        boolean erster = true;

        for (Map.Entry<String, Integer> e : stapel.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(3).toList())
        {
            text.append(erster ? "" : ",").append("{\"n\":").append(e.getValue()).append(",\"oben\":").append(e.getKey()).append("}");
            erster = false;
        }

        return text.append("]}").toString();
    }

    private static String stapelText(StackTraceElement[] stapel)
    {
        StringBuilder text = new StringBuilder("[");
        int n = 0;

        /* The top frames say what waits; the cause is often 20+ JDK frames deeper (21.10.: sshfs readdir), so keep
         * the top ones plus the first own frames below them */
        for (int i = 0; i < stapel.length && n < STAPEL_TIEFE; i++)
        {
            String rahmen = stapel[i].toString().replace("\\", "/").replace("\"", "'");
            boolean jdk = rahmen.startsWith("java.") || rahmen.startsWith("jdk.") || rahmen.startsWith("org.lwjgl.");

            if (i < 3 || !jdk)
            {
                text.append(text.length() == 1 ? "\"" : ",\"").append(rahmen).append("\"");
                n++;
            }
        }

        return text.append("]").toString();
    }

    private static long[] minuteSchreiben(int spitzen, long[] gcVorher)
    {
        long[] werte;

        synchronized (SPERRE)
        {
            werte = Arrays.copyOf(dauern, anzahl);
            anzahl = 0;
        }

        Arrays.sort(werte);
        long[] gc = gcStand();
        MemoryUsage heap = ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();

        if (werte.length > 0)
        {
            /* Spike: three times the median of the last minute, at least 50 ms (an unfocused, capped client is not a spike) */
            schwelleNs = Math.max(MIN_SCHWELLE_NS, 3L * werte[werte.length / 2]);
        }

        AufzeichnerDatei.schreiben(ORDNER, "{\"typ\":\"minute\",\"t\":" + System.currentTimeMillis() / 1000L + ",\"bilder\":" + werte.length
            + ",\"p50_ms\":" + quantil(werte, 0.5D) + ",\"p95_ms\":" + quantil(werte, 0.95D) + ",\"p99_ms\":" + quantil(werte, 0.99D)
            + ",\"max_ms\":" + quantil(werte, 1D) + ",\"spitzen\":" + spitzen + ",\"gc_n\":" + (gc[0] - gcVorher[0])
            + ",\"gc_ms\":" + (gc[1] - gcVorher[1]) + ",\"heap_used_mb\":" + heap.getUsed() / 1048576L
            + ",\"heap_committed_mb\":" + heap.getCommitted() / 1048576L + ",\"rss_mb\":" + AufzeichnerDatei.rssMb()
            + ",\"arbeitsplaetze\":" + Arbeitsplaetze.alle().size() + ",\"threads\":" + Thread.activeCount() + "}");

        return gc;
    }

    private static double quantil(long[] sortiert, double q)
    {
        if (sortiert.length == 0)
        {
            return 0D;
        }

        int i = Math.min(sortiert.length - 1, (int) Math.ceil(q * sortiert.length) - 1);

        return Math.round(sortiert[Math.max(0, i)] / 100_000D) / 10D;
    }

    private static long[] gcStand()
    {
        long n = 0L;
        long ms = 0L;

        for (GarbageCollectorMXBean bean : ManagementFactory.getGarbageCollectorMXBeans())
        {
            n += Math.max(0L, bean.getCollectionCount());
            ms += Math.max(0L, bean.getCollectionTime());
        }

        return new long[] {n, ms};
    }
}
