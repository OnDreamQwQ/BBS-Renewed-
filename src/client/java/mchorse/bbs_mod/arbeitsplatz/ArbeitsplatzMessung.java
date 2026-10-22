package mchorse.bbs_mod.arbeitsplatz;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.commands.GpuQueryPool;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.OptionalLong;

/**
 * Frame time of ONE workplace in the shared client, instead of a probe of its own (2026-10-20: performance A/B was a
 * reason for hour-long probes). CPU: nanoTime around its world and GUI pass; GPU: timestamp queries around the same
 * passes (Mojang's TimerQuery mechanism, GpuDevice.createTimestampQueryPool). Quiet (ruhe): while it runs, the other
 * workplaces do not draw -- like a probe alone on the GPU; their image requests wait. Render thread only.
 */
public final class ArbeitsplatzMessung
{
    /** Frames whose GPU values may still be in flight */
    private static final int RING = 8;
    private static final double LAENGSTENS_S = 30D;

    private static Arbeitsplatz ap;
    private static boolean ruhe;
    private static long bisNs;
    private static int nachlauf;
    private static GpuQueryPool pool;
    private static int slot;
    private static long cpuNs;
    private static long cpuStart;
    private static final boolean[] welt = new boolean[RING];
    private static final ArrayDeque<Integer> offen = new ArrayDeque<>();
    private static final List<Long> cpu = new ArrayList<>();
    private static final List<Long> gpu = new ArrayList<>();
    private static String ergebnis = "{\"ok\":false,\"error\":\"no measurement yet\"}";

    private ArbeitsplatzMessung()
    {}

    /** @return null when started, otherwise why not */
    public static String starten(Arbeitsplatz wer, double sekunden, boolean still)
    {
        if (ap != null)
        {
            return "measurement of " + ap.id + " is running, ends in " + Math.max(0L, (bisNs - System.nanoTime()) / 1_000_000_000L) + " s";
        }

        if (still)
        {
            for (Arbeitsplatz anderer : Arbeitsplaetze.alle())
            {
                if (anderer != wer && ArbeitsplatzAufnahme.laeuft(anderer))
                {
                    return "quiet measurement would drop frames of " + anderer.id + "'s recording; retry later or ruhe=0";
                }
            }
        }

        if (pool == null)
        {
            pool = RenderSystem.getDevice().createTimestampQueryPool(RING * 4);
        }

        ap = wer;
        ruhe = still;
        bisNs = System.nanoTime() + (long) (Math.min(LAENGSTENS_S, Math.max(1D, sekunden)) * 1_000_000_000D);
        nachlauf = 0;
        cpu.clear();
        gpu.clear();
        offen.clear();
        ergebnis = "{\"ok\":true,\"laeuft\":true,\"arbeitsplatz\":\"" + wer.id + "\"}";

        return null;
    }

    /** Other workplaces skip drawing during a quiet measurement */
    public static boolean ruht(Arbeitsplatz wer)
    {
        return ap != null && ruhe && wer != ap;
    }

    /** The measured workplace draws every frame, image request or not */
    public static boolean misst(Arbeitsplatz wer)
    {
        return ap != null && wer == ap && nachlauf == 0;
    }

    /** teil 0 = world pass, 1 = GUI pass */
    public static void anfang(Arbeitsplatz wer, int teil)
    {
        if (!misst(wer))
        {
            return;
        }

        cpuStart = System.nanoTime();
        RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, slot * 4 + teil * 2);
    }

    public static void ende(Arbeitsplatz wer, int teil)
    {
        if (!misst(wer))
        {
            return;
        }

        RenderSystem.getDevice().createCommandEncoder().writeTimestamp(pool, slot * 4 + teil * 2 + 1);
        cpuNs += System.nanoTime() - cpuStart;
        welt[slot] |= teil == 0;
    }

    /** Once per frame after the workplaces were drawn (Arbeitsplaetze.zeichnen) */
    public static void bild()
    {
        if (ap == null)
        {
            return;
        }

        einsammeln();

        if (nachlauf == 0 && cpuNs > 0L)
        {
            cpu.add(cpuNs);
            offen.add(slot);
            slot = (slot + 1) % RING;
            welt[slot] = false;
            cpuNs = 0L;

            /* Ring full: the oldest frame's GPU values never arrived in time, drop it rather than overwrite silently */
            if (offen.size() >= RING)
            {
                offen.poll();
            }
        }

        if (nachlauf == 0 && System.nanoTime() > bisNs)
        {
            nachlauf = 1;
        }
        else if (nachlauf > 0 && (offen.isEmpty() || ++nachlauf > RING * 2))
        {
            abschliessen();
        }
    }

    public static String ergebnis()
    {
        return ergebnis;
    }

    private static void einsammeln()
    {
        double tick = RenderSystem.getDevice().getDeviceInfo().timestampPeriod();

        while (!offen.isEmpty())
        {
            int s = offen.peek();
            OptionalLong[] werte = pool.getValues(s * 4, 4);
            boolean mitWelt = welt[s];

            if (!werte[2].isPresent() || !werte[3].isPresent() || (mitWelt && (!werte[0].isPresent() || !werte[1].isPresent())))
            {
                return;
            }

            long ticks = werte[3].getAsLong() - werte[2].getAsLong() + (mitWelt ? werte[1].getAsLong() - werte[0].getAsLong() : 0L);

            gpu.add((long) (ticks * tick));
            offen.poll();
        }
    }

    private static void abschliessen()
    {
        ergebnis = "{\"ok\":true,\"laeuft\":false,\"arbeitsplatz\":\"" + ap.id + "\",\"ruhe\":" + ruhe + ",\"bilder\":" + cpu.size()
            + ",\"gpuBilder\":" + gpu.size() + ",\"cpu_ms\":" + stat(cpu) + ",\"gpu_ms\":" + stat(gpu) + "}";
        ap = null;
        offen.clear();
    }

    private static String stat(List<Long> ns)
    {
        if (ns.isEmpty())
        {
            return "null";
        }

        List<Long> s = new ArrayList<>(ns);
        double summe = 0D;

        Collections.sort(s);

        for (long v : s)
        {
            summe += v;
        }

        return String.format(java.util.Locale.ROOT, "{\"mittel\":%.3f,\"p50\":%.3f,\"p95\":%.3f,\"max\":%.3f}", summe / s.size() / 1E6D,
            s.get(s.size() / 2) / 1E6D, s.get(Math.min(s.size() - 1, (int) (s.size() * 0.95D))) / 1E6D, s.get(s.size() - 1) / 1E6D);
    }
}
