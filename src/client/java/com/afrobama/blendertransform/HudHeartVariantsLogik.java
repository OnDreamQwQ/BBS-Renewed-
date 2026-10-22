package com.afrobama.blendertransform;

public final class HudHeartVariantsLogik
{
    private HudHeartVariantsLogik() {}

    public static boolean hardcore(boolean original)
    {
        return HudZeichnenLogik.recordedHardcore(original);
    }

    public static long healthMillis(long original) { return HudZeichnenLogik.recordedHealthMillis(original); }
}
