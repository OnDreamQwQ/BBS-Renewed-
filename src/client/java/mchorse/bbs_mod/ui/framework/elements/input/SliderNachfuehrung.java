package mchorse.bbs_mod.ui.framework.elements.input;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.utils.resizers.constraint.BoundsResizer;
import mchorse.bbs_mod.utils.MathUtils;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * A slider whose own value rescales the UI (ui_scale) moves its window so the handle stays
 * under the cursor, like zooming about the pointer. Without it the window grows around its
 * centre and the handle ran 404 px away from an 88 px hand (measured 2026-10-18).
 *
 * State lives here rather than in the slider, so the slider's fields stay hot-swappable.
 */
public final class SliderNachfuehrung
{
    private static final Map<UISliderTrackpad, Griff> GRIFFE = new WeakHashMap<>();

    /** The title stays this far inside the screen, so UIOverlay never resets the window mid-drag. */
    private static final int TITEL = 24;

    private SliderNachfuehrung()
    {}

    /** Keep this slider's handle under the cursor when dragging it rescales the UI. */
    public static void an(UISliderTrackpad slider)
    {
        GRIFFE.put(slider, new Griff());
    }

    /** At the press, before the press itself moves the value (that may already rescale the UI). */
    static void griff(UISliderTrackpad slider, UIContext context, boolean aufGriff)
    {
        Griff griff = GRIFFE.get(slider);

        if (griff == null)
        {
            return;
        }

        griff.versatzX = aufGriff ? context.mouseX - slider.getHandleCenter() : 0;
        griff.versatzY = context.mouseY - slider.area.my();
        griff.skala = BBSModClient.getGUIScale();
    }

    /**
     * After the UI changed scale, shift the window by the gap between cursor and handle.
     * Mouse and area are both in this frame's units, so the gap is exact; this frame still
     * draws at the old spot, the next one at the new.
     */
    static void folgen(UISliderTrackpad slider, UIContext context)
    {
        Griff griff = GRIFFE.get(slider);
        float skala = BBSModClient.getGUIScale();

        if (griff == null || skala == griff.skala)
        {
            return;
        }

        griff.skala = skala;

        UIElement element = slider.getParent();

        while (element != null && !(element instanceof UIOverlayPanel))
        {
            element = element.getParent();
        }

        if (!(element instanceof UIOverlayPanel panel) || panel.getParent() == null)
        {
            return;
        }

        /* A window pinned at the screen edge cannot follow; during this drag it may slide past
         * the sides (the user's layout hit the left edge at 2.47, measured 2026-10-18) */
        if (panel.getFlex().post instanceof BoundsResizer bounds && griff.bounds == null)
        {
            griff.bounds = bounds;
            griff.polster = bounds.padding;
            griff.panel = panel;
            bounds.padding = -(panel.area.w - TITEL * 2);
        }

        UIElement schirm = panel.getParent();
        int dx = context.mouseX - slider.getHandleCenter() - griff.versatzX;
        int zielY = MathUtils.clamp(panel.area.y + context.mouseY - slider.area.my() - griff.versatzY,
            schirm.area.y, schirm.area.ey() - TITEL);
        int dy = zielY - panel.area.y;

        if (dx == 0 && dy == 0)
        {
            return;
        }

        int vorherX = panel.area.x;
        int vorherY = panel.area.y;

        panel.getFlex().x.offset += dx;
        panel.getFlex().y.offset += dy;
        panel.getParent().resize();

        /* At the screen edge the bounds hold the window back; keep only the part that moved,
         * or the offset grows every rescale (measured: -2726 after one drag) */
        panel.getFlex().x.offset -= dx - (panel.area.x - vorherX);
        panel.getFlex().y.offset -= dy - (panel.area.y - vorherY);
    }

    /** Drag over: the window goes back inside the screen. */
    static void loslassen(UISliderTrackpad slider)
    {
        Griff griff = GRIFFE.get(slider);

        if (griff == null || griff.bounds == null)
        {
            return;
        }

        griff.bounds.padding = griff.polster;
        griff.bounds = null;

        if (griff.panel != null && griff.panel.getParent() != null)
        {
            griff.panel.getParent().resize();
        }

        griff.panel = null;
    }

    private static final class Griff
    {
        private int versatzX;
        private int versatzY;
        private float skala;
        private BoundsResizer bounds;
        private int polster;
        private UIOverlayPanel panel;
    }
}
