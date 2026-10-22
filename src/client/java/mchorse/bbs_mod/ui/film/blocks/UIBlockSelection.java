package mchorse.bbs_mod.ui.film.blocks;

import com.mojang.blaze3d.platform.InputConstants;
import mchorse.bbs_mod.client.AddonRegister;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.UIFilmPreview;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.UIScrollView;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** An editor-only layer. Picking uses the viewport camera, including orthographic rays. */
public final class UIBlockSelection extends UIElement implements AddonRegister.ViewportPointer
{
    public final BlockSelection selection = new BlockSelection();
    final UIFilmPanel panel;
    final UIBlockSelectionControls controls;
    private final UIScrollView scroll = new UIScrollView();
    private final UIButton button;
    private boolean active, dragging, subtract;
    private BlockPos first, last;
    private Object film, world;
    private String status = "";

    public UIBlockSelection(UIFilmPreview preview)
    {
        this.panel = preview.getFilmPanel();
        this.full(preview);
        this.controls = new UIBlockSelectionControls(this);
        this.scroll.relative(this).x(1F, -8).y(36).w(230).h(1F, -76).anchor(1F, 0F);
        this.scroll.column().vertical().stretch().scroll();
        this.scroll.add(this.controls);
        this.button = new UIButton(IKey.raw("Blocks"), button -> this.toggle());
        this.button.tooltip(IKey.raw("Select world blocks and animate them individually (Ctrl+Shift+B)"));
        this.button.relative(this).x(1F, -8).y(1F, -12).w(66).h(20).anchor(1F, 1F);
        this.add(this.button, this.scroll);
        this.scroll.setVisible(false);
        this.keys().register(Keys.WORLD_BLOCK_SELECTION, this::toggle).inside();
        this.keys().register(Keys.UNDO, this.selection::undo).inside().active(() -> this.active);
        this.keys().register(Keys.CLOSE, () ->
        {
            if (this.dragging) this.cancelStroke();
            else this.toggle();
        }).inside().active(() -> this.active);
    }

    public void toggle()
    {
        if (BlockTools.enabled == null || !BlockTools.enabled.get()) return;
        this.cancelStroke();
        this.active = !this.active;
        this.scroll.setVisible(this.active);
        this.button.label = IKey.raw(this.active ? "Blocks: ON" : "Blocks");
        this.resize();
    }

    public static boolean history(UIFilmPanel panel, boolean redo)
    {
        for (UIBlockSelection tool : panel.preview.getChildren(UIBlockSelection.class))
        {
            if (tool.active && BlockTools.enabled.get() && tool.area.isInside(panel.getContext()))
            {
                if (tool.dragging) { tool.cancelStroke(); return true; }
                if (redo) tool.selection.redo();
                else tool.selection.undo();
                return true;
            }
        }
        return false;
    }

    void cancelStroke()
    {
        this.selection.cancel();
        this.dragging = false;
        this.first = this.last = null;
    }

    @Override public boolean press(UIContext context) { return this.active && this.subMouseClicked(context); }
    @Override public boolean release(UIContext context) { return this.dragging && this.subMouseReleased(context); }

    private boolean inViewport(UIContext context)
    {
        return this.panel.preview.getViewport().isInside(context) && !this.scroll.area.isInside(context)
            && !this.button.area.isInside(context);
    }

    private BlockHitResult target(UIContext context)
    {
        var camera = this.panel.getCamera();
        var area = this.panel.preview.getViewport();
        Vector3f offset = new Vector3f();
        Vector3f direction = camera.getMouseRay(context.mouseX, context.mouseY, area.x, area.y, area.w, area.h, offset);
        Vec3 start = new Vec3(camera.position.x + offset.x, camera.position.y + offset.y, camera.position.z + offset.z);
        Vec3 end = start.add(direction.x * 128D, direction.y * 128D, direction.z * 128D);
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        BlockHitResult hit = mc.level.clip(new ClipContext(start, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private void paint(UIContext context)
    {
        BlockHitResult hit = this.target(context);
        if (hit == null) return;
        this.last = hit.getBlockPos().immutable();
        if (this.first == null) this.first = this.last;
        if (this.controls.mode == 0)
            this.selection.brush(Minecraft.getInstance().level, this.last, hit.getDirection(), this.controls.radius, this.subtract);
    }

    @Override
    protected boolean subMouseClicked(UIContext context)
    {
        if (!this.active || !this.inViewport(context) || context.mouseButton != 0) return super.subMouseClicked(context);
        this.selection.begin();
        this.dragging = true;
        this.subtract = Window.isShiftPressed();
        this.paint(context);
        return true;
    }

    @Override
    protected boolean subMouseReleased(UIContext context)
    {
        if (!this.dragging || context.mouseButton != 0) return super.subMouseReleased(context);
        if (this.inViewport(context)) this.paint(context);
        if (this.controls.mode == 1 && this.first != null && this.last != null)
            this.selection.box(Minecraft.getInstance().level, this.first, this.last, this.subtract);
        this.selection.finish();
        this.dragging = false;
        this.first = this.last = null;
        return true;
    }

    @Override
    public void render(UIContext context)
    {
        var currentWorld = Minecraft.getInstance().level;
        if (this.film != this.panel.getData() || this.world != currentWorld)
        {
            this.cancelStroke();
            this.selection.reset();
            this.film = this.panel.getData();
            this.world = currentWorld;
        }
        /* Checked every frame: the sidebar opens, closes and changes width on its own resize */
        int rechts = -8 - SeitenleistenAbstand.breite(this);

        if (this.button.getFlex().x.offset != rechts)
        {
            this.button.getFlex().x.offset = rechts;
            this.scroll.getFlex().x.offset = rechts;
            this.resize();
        }

        boolean enabled = BlockTools.enabled != null && BlockTools.enabled.get();
        this.button.setVisible(enabled && this.panel.getData() != null);
        this.scroll.setVisible(enabled && this.active);
        if (enabled && this.active)
        {
            if (this.dragging && this.inViewport(context)) this.paint(context);
            BlockSelectionOverlay.draw(context, this.panel, this.selection, this.first, this.last);
            String status = this.selection.size() + " / " + BlockSelection.LIMIT + " selected\n" + this.selection.message;
            if (!status.equals(this.status)) { this.controls.status.text(status); this.status = status; }
            context.batcher.box(this.scroll.area.x, this.scroll.area.y, this.scroll.area.ex(), this.scroll.area.ey(), 0xF0252525);
        }
        super.render(context);
    }
}
