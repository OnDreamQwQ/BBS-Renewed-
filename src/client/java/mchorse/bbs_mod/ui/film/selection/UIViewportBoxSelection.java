package mchorse.bbs_mod.ui.film.selection;

import com.mojang.blaze3d.platform.InputConstants;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.client.AddonRegister;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.graphics.window.PointerModifiers;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmPreview;
import mchorse.bbs_mod.ui.film.replays.UIReplayWurzelTransform;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.input.UIPropTransform;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.framework.elements.utils.StencilMap;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.ui.utils.StencilFormFramebuffer;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.Pair;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Shift-click is deferred unchanged; only a drag claims the viewport gesture. */
public final class UIViewportBoxSelection extends UIElement implements AddonRegister.ViewportHooks
{
    private static ValueBoolean enabled;
    private final UIFilmPanel panel;
    private Film film;
    private boolean armed, dragged, pending, bones, rig, subtract, forwarding;
    private int ax, ay, bx, by, refresh;
    private Set<Integer> hits;
    private Map<Integer, Pair<Form, String>> picks;
    private int widgets, modifiers;

    public static void register()
    {
        if (enabled != null) return;
        BBSMod.setupConfig(Icons.POINTER, "viewport_box_selection", BBSMod.getSettingsPath("viewport_box_selection.json"), builder ->
        {
            builder.category("general");
            enabled = builder.getBoolean("enabled", true);
        });
        mchorse.bbs_mod.client.AddonRegister.VORSCHAU_EBENEN.add(UIViewportBoxSelection::new);
    }

    @Override public boolean selectingReplays() { return this.armed && this.dragged && !this.bones; }
    @Override public boolean needsFresh() { return this.armed || this.refresh > 0; }
    @Override public boolean press(UIContext context) { return this.subMouseClicked(context); }
    @Override public boolean release(UIContext context) { return this.subMouseReleased(context); }

    /** Called only after a freshly rendered selection pass, never from its cached hover result. */
    @Override
    public void capture(StencilFormFramebuffer stencil, StencilMap map)
    {
        if (this.refresh > 0) this.refresh--;
        if (!this.armed || !this.pending || this.hits != null) return;
        this.hits = StencilRectangle.read(stencil, this.panel.preview.getViewport(), this.ax, this.ay, this.bx, this.by);
        this.picks = new HashMap<>(map.indexMap);
        this.widgets = this.rig ? map.widgetBasis : 0;
    }

    public UIViewportBoxSelection(UIFilmPreview preview)
    {
        this.panel = preview.getFilmPanel();
        this.full(preview);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (this.forwarding) return false;
        if (this.armed)
        {
            if (context.mouseButton == 1) this.cancel();
            return true;
        }
        if (enabled == null || !enabled.get() || context.mouseButton != 0 || !Window.isShiftPressed()
            || this.panel.getData() == null || this.panel.isFlying() || !this.panel.preview.getViewport().isInside(context)) return false;
        if (this.panel.getController().isControlling() || this.panel.getController().isRecording()) return false;
        UIPropTransform transform = UIReplayWurzelTransform.filmTransform(this.panel);
        if (transform != null && transform.isEditing()) return false;
        this.film = this.panel.getData();
        this.modifiers = PointerModifiers.capture();
        this.rig = false;
        this.bones = !Window.isAltPressed() && (this.rig || this.panel.replayEditor.keyframeEditor != null
            && this.panel.replayEditor.keyframeEditor.editor instanceof UIPoseKeyframeFactory);
        this.subtract = Window.isCtrlPressed();
        this.ax = this.bx = context.mouseX;
        this.ay = this.by = context.mouseY;
        this.armed = true;
        return true;
    }

    private void move(UIContext context)
    {
        Area viewport = this.panel.preview.getViewport();
        this.bx = Math.max(viewport.x, Math.min(viewport.ex(), context.mouseX));
        this.by = Math.max(viewport.y, Math.min(viewport.ey(), context.mouseY));
        this.dragged |= Math.abs(this.bx - this.ax) >= 3 || Math.abs(this.by - this.ay) >= 3;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (!this.armed || context.mouseButton != 0) return false;
        this.move(context);
        if (this.dragged) this.pending = true;
        else
        {
            this.cancel();
            this.forwarding = true;
            try
            {
                PointerModifiers.dispatch(this.modifiers, () ->
                {
                    this.panel.preview.mouseClicked(context);
                    this.panel.preview.mouseReleased(context);
                });
            }
            finally { this.forwarding = false; }
        }
        return true;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (!this.armed) return false;
        if (context.getKeyCode() == InputConstants.KEY_ESCAPE) this.cancel();
        return true;
    }

    private void cancel()
    {
        this.armed = this.dragged = this.pending = false;
        this.hits = null;
        this.picks = null;
        this.film = null;
        this.refresh = 1;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.armed && (this.film != this.panel.getData()
            || enabled == null || !enabled.get())) this.cancel();
        if (this.armed && !this.pending) this.move(context);
        if (this.hits != null)
        {
            try
            {
                if (this.bones) ViewportSelectionTargets.bones(this.panel, this.hits, this.picks, this.subtract, this.widgets);
                else ViewportSelectionTargets.replays(this.panel, this.hits, this.picks, this.subtract);
            }
            finally { this.cancel(); }
        }
        if (this.armed && this.dragged)
        {
            int left = Math.min(this.ax, this.bx), right = Math.max(this.ax, this.bx);
            int top = Math.min(this.ay, this.by), bottom = Math.max(this.ay, this.by);
            int color = this.subtract ? 0xFFF19856 : 0xFF76B4FF;
            context.batcher.box(left, top, right, bottom, this.subtract ? 0x25F19856 : 0x2576B4FF);
            context.batcher.box(left, top, right, top + 1, color);
            context.batcher.box(left, bottom - 1, right, bottom, color);
            context.batcher.box(left, top, left + 1, bottom, color);
            context.batcher.box(right - 1, top, right, bottom, color);
            String target = this.bones ? (this.rig ? "controls" : "bones") : "replays";
            context.batcher.text((this.pending ? "Selecting " : this.subtract ? "Remove " : "Add ") + target + " · Esc: cancel", left + 3, top + 3, color);
        }
        super.render(context);
    }
}
