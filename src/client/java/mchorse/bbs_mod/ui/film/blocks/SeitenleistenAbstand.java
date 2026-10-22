package mchorse.bbs_mod.ui.film.blocks;

import mchorse.bbs_mod.ui.film.UISeitenleiste;
import mchorse.bbs_mod.ui.framework.elements.IUIElement;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

/**
 * Like Blender's overlays left of an open N panel: viewport layers keep their right-hand
 * controls clear of the sidebar. The Blocks button sat on the Guide sidebar and took the
 * clicks of its lowest slider (measured 2026-10-18, scale 2).
 */
final class SeitenleistenAbstand
{
    private SeitenleistenAbstand()
    {}

    /** How far the viewport sidebar reaches in from the right edge of the layer's parent, 0 without one. */
    static int breite(UIElement ebene)
    {
        UIElement vorschau = ebene.getParent();

        if (vorschau == null)
        {
            return 0;
        }

        for (IUIElement kind : vorschau.getChildren())
        {
            if (kind instanceof UISeitenleiste leiste && leiste.isVisible() && leiste.area.w > 0)
            {
                return Math.max(0, vorschau.area.ex() - leiste.area.x);
            }
        }

        return 0;
    }
}
