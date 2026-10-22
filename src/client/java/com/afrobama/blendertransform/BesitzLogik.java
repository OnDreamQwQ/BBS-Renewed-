package com.afrobama.blendertransform;

import mchorse.bbs_mod.arbeitsplatz.ArbeitsplatzBesitz;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.ticks.ScheduledTick;

/** Server ticks in the context of the workplace that started them (ServerLevelBesitzMixin, LevelTicksBesitzMixin). */
public final class BesitzLogik
{
    private BesitzLogik()
    {}

    public static void merken(Entity wesen)
    {
        ArbeitsplatzBesitz.merken(wesen);
    }

    public static void planen(ScheduledTick<?> tick)
    {
        ArbeitsplatzBesitz.planMerken(tick.pos(), tick.type());
    }

    public static Object betreten(Entity wesen)
    {
        return ArbeitsplatzBesitz.betreten(wesen);
    }

    public static Object betreten(BlockPos pos, Object typ)
    {
        return ArbeitsplatzBesitz.betretenPlan(pos, typ);
    }

    public static void verlassen(Object vorher)
    {
        ArbeitsplatzBesitz.verlassen(vorher);
    }
}
