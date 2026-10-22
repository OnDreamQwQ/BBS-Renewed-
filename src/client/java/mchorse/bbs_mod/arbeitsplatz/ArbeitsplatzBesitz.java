package mchorse.bbs_mod.arbeitsplatz;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Server-Arbeit, die ein Arbeitsplatz angestossen hat, laeuft spaeter in dessen Kontext (und damit in dessen
 * Schicht): Wesen, die im Kontext eines Arbeitsplatzes in die Welt kommen, und Block-/Fluid-Ticks, die er plant.
 * Vorher lief der normale Server-Tick immer in der Basis -- eine Schicht fuer Mob- oder Blockcode wirkte nur im
 * Tick des Pakets, das sie anstiess (Nutzer 2026-10-20: Proben fuer Servercode ersetzen).
 */
public final class ArbeitsplatzBesitz
{
    /** Rueckgabe von {@link #betreten}, wenn nichts umgeschaltet wurde. */
    public static final Object NICHTS = new Object();

    private static final Map<Entity, Arbeitsplatz> WESEN = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Plan, Arbeitsplatz> PLAENE = new ConcurrentHashMap<>();

    private ArbeitsplatzBesitz()
    {}

    /** Ein Wesen kommt in die Welt: gehoert dem Arbeitsplatz, in dessen Kontext das geschieht. */
    public static void merken(Entity wesen)
    {
        Arbeitsplatz ap = Arbeitsplaetze.aktuell();

        if (ap != null)
        {
            WESEN.put(wesen, ap);
        }
    }

    /** Ein Block-/Fluid-Tick wird geplant: er laeuft spaeter im Kontext des planenden Arbeitsplatzes. */
    public static void planMerken(BlockPos pos, Object typ)
    {
        Arbeitsplatz ap = Arbeitsplaetze.aktuell();

        if (ap != null)
        {
            PLAENE.put(new Plan(pos.asLong(), typ), ap);
        }
    }

    /** Vor dem Tick eines Wesens: Kontext seines Besitzers setzen. Ergebnis an {@link #verlassen} geben. */
    public static Object betreten(Entity wesen)
    {
        if (WESEN.isEmpty())
        {
            return NICHTS;
        }

        return umschalten(WESEN.get(wesen));
    }

    /** Vor einem geplanten Block-/Fluid-Tick: Kontext des planenden Arbeitsplatzes setzen (einmalig). */
    public static Object betretenPlan(BlockPos pos, Object typ)
    {
        if (PLAENE.isEmpty())
        {
            return NICHTS;
        }

        return umschalten(PLAENE.remove(new Plan(pos.asLong(), typ)));
    }

    public static void verlassen(Object vorher)
    {
        if (vorher != NICHTS)
        {
            Arbeitsplaetze.fremdTauschen((Arbeitsplatz) vorher);
        }
    }

    /** Arbeitsplatz geschlossen: seine Wesen und Plaene laufen wieder in der Basis. */
    static void vergessen(Arbeitsplatz ap)
    {
        synchronized (WESEN)
        {
            WESEN.values().removeIf((besitzer) -> besitzer == ap);
        }

        PLAENE.values().removeIf((besitzer) -> besitzer == ap);
    }

    /** Anzahl der Wesen und Plaene je Arbeitsplatz (fuer /arbeitsplatz?tat=liste und Pruefungen). */
    public static int[] zaehlen(Arbeitsplatz ap)
    {
        int wesen = 0;

        synchronized (WESEN)
        {
            for (Arbeitsplatz besitzer : WESEN.values())
            {
                wesen += besitzer == ap ? 1 : 0;
            }
        }

        return new int[] {wesen, (int) PLAENE.values().stream().filter((besitzer) -> besitzer == ap).count()};
    }

    private static Object umschalten(Arbeitsplatz ap)
    {
        if (ap == null || Arbeitsplaetze.finden(ap.id) != ap)
        {
            return NICHTS;
        }

        return Arbeitsplaetze.fremdTauschen(ap);
    }

    private record Plan(long pos, Object typ)
    {}
}
