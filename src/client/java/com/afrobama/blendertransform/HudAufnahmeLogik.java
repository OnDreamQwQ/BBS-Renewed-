package com.afrobama.blendertransform;

import mchorse.bbs_mod.film.capture.HudCaptureScopes;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class HudAufnahmeLogik
{
    private HudAufnahmeLogik() {}
    public static void anfang(String kind, GuiGraphicsExtractor graphics) { HudCaptureScopes.begin(kind, graphics); }
    public static void ende(String kind, GuiGraphicsExtractor graphics) { HudCaptureScopes.end(kind, graphics); }
    public static void toastAnfang(Object toast, GuiGraphicsExtractor graphics) { HudCaptureScopes.begin(HudCaptureScopes.toastKind(toast), graphics); }
    public static void toastEnde(Object toast, GuiGraphicsExtractor graphics) { HudCaptureScopes.end(HudCaptureScopes.toastKind(toast), graphics); }
}
