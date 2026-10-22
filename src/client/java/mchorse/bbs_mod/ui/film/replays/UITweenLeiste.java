package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmPreview;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIIcon;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.UIKeyframeSheet;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import mchorse.bbs_mod.utils.MathUtils;
import mchorse.bbs_mod.utils.pose.Pose;

import java.util.List;

/**
 * Tween-Regler am unteren Viewport-Rand (Houdinis Animationsleiste, animBots Tween Machine): ziehen
 * mischt die Pose am Cursor live, Loslassen behaelt, Rechtsklick/Esc verwirft, der Griff springt zur
 * Mitte zurueck. Shift ueberzieht bis 150 %, Strg rastet auf 12,5 %. Die Marken setzen ihren Wert mit
 * einem Klick. Links der Modus (Tween, Blend to Neighbor, Push/Relax), Rechnung in {@link PoseMischung}.
 * Ein- und ausgeblendet ueber den Breakdowner-Knopf der Werkzeugleiste ({@link #knopf}).
 */
public class UITweenLeiste extends UIElement
{
    private static final int[] ARTEN = {PoseMischung.TWEEN, PoseMischung.NACHBAR, PoseMischung.PUSH_RELAX};
    private static final String[] NAMEN = {"Tween", "Neighbor", "Push | Relax"};
    private static final float[] MARKEN = {-1F, -0.75F, -0.5F, -0.25F, 0.25F, 0.5F, 0.75F, 1F};
    private static final int BREITE = 300;
    private static final int HOEHE = 20;
    private static final int MODUS = 76;

    public final UIIcon knopf;
    private final UIFilmPreview preview;
    private boolean offen;
    private int modus;
    private PoseMischung zug;
    private float wert;

    public UITweenLeiste(UIFilmPreview preview)
    {
        this.preview = preview;
        this.knopf = new UIIcon(Icons.BREAKDOWNER, (b) -> this.offen = !this.offen);
        this.knopf.tooltip(IKey.raw("Tween slider: blend the pose between the keys (Shift+E breakdown)"));
    }

    public static boolean offen(UIFilmPreview preview)
    {
        List<UITweenLeiste> l = preview.getChildren(UITweenLeiste.class);

        return !l.isEmpty() && l.get(0).offen;
    }

    private int links() { return this.preview.getViewport().mx() - BREITE / 2; }
    private int oben() { return this.preview.getViewport().ey() - HOEHE - 8; }
    private int bahnX() { return this.links() + MODUS + 10; }
    private int bahnB() { return BREITE - MODUS - 20; }

    private float wertBei(int mausX, boolean frei)
    {
        float f = (mausX - (this.bahnX() + this.bahnB() / 2F)) / (this.bahnB() / 2F);

        f = MathUtils.clamp(f, frei && Window.isShiftPressed() ? -1.5F : -1F, frei && Window.isShiftPressed() ? 1.5F : 1F);

        return frei && Window.isCtrlPressed() ? Math.round(f * 8F) / 8F : f;
    }

    /** Pose-Spur des gewaehlten Keys (auch Overlays), sonst die "pose"-Spur des Replays; Knochen aus der Liste des Pose-Editors */
    private PoseMischung starten(UIContext context)
    {
        UIFilmPanel panel = mchorse.bbs_mod.BBSModClient.getDashboard().getPanel(UIFilmPanel.class);
        var editor = panel.replayEditor.keyframeEditor;
        UIKeyframeSheet sheet = null;
        List<String> knochen = List.of();

        if (editor != null && editor.editor instanceof UIPoseKeyframeFactory pose && pose.getKeyframe() != null)
        {
            sheet = editor.view.getGraph().getSheet(pose.getKeyframe());
            knochen = pose.poseEditor.groups.list.getCurrent();
        }

        if (sheet == null && editor != null && editor.view != null)
        {
            sheet = editor.view.getGraph().getSheets().stream().filter((s) -> s.id.equals("pose")).findFirst().orElse(null);
        }

        PoseMischung m = sheet == null || !(sheet.channel.getFactory().createEmpty() instanceof Pose) ? null : PoseMischung.starten(sheet, panel.getCursor(), knochen);

        if (m == null)
        {
            context.notifyInfo(IKey.raw("Tween needs a replay with a pose key before and after the cursor"));
        }

        return m;
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.offen || context.mouseY < this.oben() || context.mouseY > this.oben() + HOEHE
            || context.mouseX < this.links() || context.mouseX > this.links() + BREITE)
        {
            return false;
        }

        if (this.zug != null)
        {
            this.zug.beenden(context.mouseButton == 0);
            this.zug = null;
        }
        else if (context.mouseX < this.links() + MODUS)
        {
            this.modus = (this.modus + 1) % ARTEN.length;
        }
        else if (context.mouseButton == 0 && (this.zug = this.starten(context)) != null)
        {
            float f = this.wertBei(context.mouseX, false);

            for (float marke : MARKEN)
            {
                if (Math.abs(this.bahnX() + (marke + 1F) / 2F * this.bahnB() - context.mouseX) <= 3)
                {
                    this.zug.anwenden(ARTEN[this.modus], marke);
                    this.zug.beenden(true);
                    this.zug = null;

                    return true;
                }
            }

            this.zug.halten().anwenden(ARTEN[this.modus], this.wert = f);
        }

        return true;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (this.zug != null && context.mouseButton == 0)
        {
            this.zug.beenden(true);
            this.zug = null;

            return true;
        }

        return false;
    }

    @Override
    protected boolean subKeyPressed(UIContext context)
    {
        if (this.zug != null && context.isPressed(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE))
        {
            this.zug.beenden(false);
            this.zug = null;

            return true;
        }

        return false;
    }

    @Override
    public void render(UIContext context)
    {
        if (this.offen)
        {
            if (this.zug != null)
            {
                float f = this.wertBei(context.mouseX, true);

                if (f != this.wert)
                {
                    this.zug.anwenden(ARTEN[this.modus], this.wert = f);
                }
            }

            this.zeichnen(context);
        }

        super.render(context);
    }

    private void zeichnen(UIContext context)
    {
        int x = this.links();
        int y = this.oben();
        int bx = this.bahnX();
        int bb = this.bahnB();
        int mitte = y + HOEHE / 2;
        float griff = this.zug == null ? 0F : this.wert;
        int gx = (int) (bx + (griff + 1F) / 2F * bb);

        context.batcher.box(x, y, x + BREITE, y + HOEHE, 0xD9121212);
        context.batcher.box(x + MODUS, y + 3, x + MODUS + 1, y + HOEHE - 3, 0x33FFFFFF);
        context.batcher.text(NAMEN[this.modus], x + 6, mitte - 4, 0xFFE0E0E0);
        context.batcher.box(bx, mitte - 1, bx + bb, mitte + 1, 0xFF5A5A5A);
        context.batcher.box(bx + bb / 2F - 0.5F, y + 4, bx + bb / 2F + 0.5F, y + HOEHE - 4, 0xFF9A9A9A);

        for (float marke : MARKEN)
        {
            float mx = bx + (marke + 1F) / 2F * bb;
            int hoch = Math.abs(marke) == 1F || Math.abs(marke) == 0.5F ? 5 : 3;

            context.batcher.box(mx - 0.5F, mitte - hoch, mx + 0.5F, mitte + hoch, 0xFF7A7A7A);
        }

        context.batcher.box(gx - 3, y + 3, gx + 3, y + HOEHE - 3, this.zug == null ? 0xFFD9B85C : 0xFFF0D080);

        if (this.zug != null)
        {
            context.batcher.textCard(NAMEN[this.modus] + " " + Math.round(this.wert * 100F) + " %   release keep · RMB/Esc cancel", gx + 8, y - 14);
        }
        else if (context.mouseX >= x && context.mouseX <= x + BREITE && context.mouseY >= y && context.mouseY <= y + HOEHE)
        {
            context.batcher.textCard("Drag to blend · Shift overshoot · Ctrl 12.5 % steps · click a tick to set it", x, y - 14);
        }
    }
}
