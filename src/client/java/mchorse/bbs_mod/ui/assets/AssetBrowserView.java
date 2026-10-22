package mchorse.bbs_mod.ui.assets;

import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.buttons.UIButton;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.utils.UIRenderable;
import java.util.ArrayList;
import java.util.List;

/** Asset-browser layout, connections and presentation; model operations stay in the panel. */
final class AssetBrowserView
{
    final UITextbox search;
    final UITextbox localPath;
    final UIList<AssetEntry> results;

    AssetBrowserView(UIAssetBrowserPanel panel)
    {
        UIElement toolbar = new UIElement();
        toolbar.relative(panel).xy(8, 6).w(1F, -16).h(24).row(4).width(112);
        toolbar.add(button("Library", () -> panel.library()),
            button("Sketchfab", () -> { panel.online = true; panel.fetch(false); }),
            button("Community", () -> panel.browse(AssetCatalog.COMMUNITY)),
            button("Connections", () -> connections(panel)));
        this.search = new UITextbox(200, text -> { if (!panel.online) panel.resultsFilter(text); });
        this.search.textbox.setPlaceholder(IKey.raw("Search models"));
        this.search.relative(panel).xy(8, 36).w(0.4F, -112).h(22);
        UIButton find = button("Search", () -> { if (panel.online) panel.fetch(false); else panel.library(); });
        find.relative(panel).x(0.4F, -100).y(36).w(92).h(22);

        this.results = new UIList<AssetEntry>(items -> { if (!items.isEmpty()) panel.select(items.get(0)); })
        {
            @Override
            protected String elementToString(UIContext context, int index, AssetEntry entry)
            {
                return entry.toString();
            }
        };
        this.results.background();
        this.results.relative(panel).xy(8, 64).w(0.4F, -16).h(1F, -170);
        panel.preview.relative(panel).x(0.4F).y(36).w(0.6F, -8).h(1F, -226);
        UIButton more = button("Load next page", () -> panel.fetch(true));
        more.relative(panel).x(8).y(1F, -100).w(0.4F, -16).h(22);
        UIButton source = button("View source / 3D preview", () ->
        {
            if (panel.selected != null && !panel.selected.source().isEmpty()) panel.browse(panel.selected.source());
        });
        source.relative(panel).x(0.4F).y(1F, -142).w(0.3F, -4).h(24);
        UIButton install = button("Import to library", panel::importSelected);
        install.relative(panel).x(0.7F).y(1F, -142).w(0.3F, -8).h(24);
        UIButton add = button("Add model to open film", panel::addToFilm);
        add.relative(panel).x(0.4F).y(1F, -112).w(0.6F, -8).h(24);
        UIButton animation = button("Preview animation", panel::cycleAnimation);
        animation.relative(panel).x(0.7F).y(1F, -174).w(0.3F, -8).h(24);
        this.localPath = new UITextbox(4096, null);
        this.localPath.textbox.setPlaceholder(IKey.raw("Local model package: folder, ZIP or model file"));
        this.localPath.relative(panel).x(8).y(1F, -70).w(1F, -150).h(22);
        UIButton local = button("Import local", panel::importLocal);
        local.relative(panel).x(1F, -134).y(1F, -70).w(126).h(22);
        panel.add(new UIRenderable(context -> drawDetails(panel, context)), toolbar, this.search, find, this.results,
            panel.preview, more, source, install, add, animation, this.localPath, local);
    }

    static void connections(UIAssetBrowserPanel owner)
    {
        UIOverlayPanel overlay = new UIOverlayPanel(IKey.raw("Asset browser connections"));
        overlay.content.column(6).vertical().stretch().padding(12);
        UITextbox token = field(overlay, "Sketchfab API token file (optional; never paste the token)", owner.settings.sketchfabTokenFile);
        UITextbox blender = field(overlay, "Blender executable for automatic glTF/GLB import", owner.settings.blender);
        UITextbox exporter = field(overlay, "BBS exporter ZIP or directory containing io_export_bobj", owner.settings.exporter);
        overlay.content.add(button("Save connections", () ->
        {
            try
            {
                AssetSettings settings = new AssetSettings();
                settings.sketchfabTokenFile = token.getText();
                settings.blender = blender.getText();
                settings.exporter = exporter.getText();
                settings.save(owner.settingsPath);
                owner.settings = settings;
                owner.status = "Connections saved. Community uses your normal Discord website login.";
                overlay.close();
            }
            catch (Exception error) { owner.status = "Cannot save connections: " + error.getMessage(); }
        }));
        UIOverlay.addOverlay(owner.getContext(), overlay, 600, 250);
    }

    private static UITextbox field(UIOverlayPanel panel, String label, String value)
    {
        panel.content.add(new mchorse.bbs_mod.ui.framework.elements.utils.UILabel(IKey.raw(label)).h(18));
        UITextbox input = new UITextbox(4096, null);
        input.setText(value);
        input.h(22);
        panel.content.add(input);
        return input;
    }

    static void cycleAnimation(UIAssetBrowserPanel panel)
    {
        if (panel.selected == null || panel.selected.model().isEmpty())
        {
            panel.status = "Import and select a local model to preview its animations.";
            return;
        }
        mchorse.bbs_mod.cubic.ModelInstance model = BBSModClient.getModels().getModel(panel.selected.model());
        if (model == null) { panel.status = "Model is still loading."; return; }
        List<String> names = new ArrayList<>(model.animations.animations.keySet().stream().sorted().toList());
        names.add(0, "");
        ModelForm form = (ModelForm) panel.preview.form;
        String current = form.actions.get().getConfig("idle").name;
        String next = names.get((Math.max(0, names.indexOf(current)) + 1) % names.size());
        mchorse.bbs_mod.cubic.animation.ActionsConfig actions = new mchorse.bbs_mod.cubic.animation.ActionsConfig();
        actions.actions.put("idle", new mchorse.bbs_mod.cubic.animation.ActionConfig(next));
        form.actions.set(actions);
        panel.status = next.isEmpty() ? "Animation preview: rest pose" : "Animation preview: " + next + ". This choice is retained when adding to the film.";
    }

    static void drawDetails(UIAssetBrowserPanel panel, UIContext context)
    {
        context.batcher.box(panel.area.x, panel.area.y, panel.area.ex(), panel.area.ey(), 0xFF202124);
        for (mchorse.bbs_mod.ui.framework.elements.IUIElement child : panel.getChildren())
        {
            if (!(child instanceof UIButton button)) continue;
            boolean local = panel.selected != null && !panel.selected.model().isEmpty();
            switch (button.label.get())
            {
                case "Load next page" -> button.setEnabled(panel.online && !panel.next.isEmpty() && !panel.busy);
                case "Import to library" -> button.setEnabled(panel.selected != null && !local && !panel.busy);
                case "Add model to open film", "Preview animation" -> button.setEnabled(local && !panel.busy);
                case "View source / 3D preview" -> button.setEnabled(panel.selected != null && !panel.selected.source().isEmpty());
                case "Import local" -> button.setEnabled(!panel.busy);
            }
        }
        int x = panel.area.x + (int) (panel.area.w * 0.4F);
        int width = Math.max(1, panel.area.ex() - x - 10);
        if (panel.selected != null)
        {
            if (panel.selected.model().isEmpty() && !panel.selected.thumbnail().isEmpty())
            {
                mchorse.bbs_mod.graphics.texture.Texture texture = BBSModClient.getTextures().getTexture(Link.create(panel.selected.thumbnail()));
                if (texture != BBSModClient.getTextures().getError())
                {
                    float scale = Math.min(width / (float) Math.max(1, texture.width), panel.preview.area.h / (float) Math.max(1, texture.height));
                    context.batcher.texturedBox(texture, 0xFFFFFFFF, x, panel.preview.area.y, texture.width * scale,
                        texture.height * scale, 0, 0, texture.width, texture.height);
                }
            }
            context.batcher.text(context.batcher.getFont().limitToWidth(panel.selected.toString(), width), x, panel.area.ey() - 180, 0xFFFFFFFF);
            context.batcher.text(context.batcher.getFont().limitToWidth(panel.selected.license(), width), x, panel.area.ey() - 162, 0xFFB8C1CC);
        }
        String[] lines = panel.status.replace('\n', ' ').split("(?<=\\G.{110})");
        for (int i = 0; i < Math.min(3, lines.length); i++)
        {
            context.batcher.text(context.batcher.getFont().limitToWidth(lines[i], panel.area.w - 16), panel.area.x + 8,
                panel.area.ey() - 42 + i * 12, 0xFFB8C1CC);
        }
    }

    private static UIButton button(String label, Runnable action)
    {
        return new UIButton(IKey.raw(label), button -> action.run());
    }
}
