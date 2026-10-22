package mchorse.bbs_mod.ui.assets;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.ModelForm;
import mchorse.bbs_mod.ui.dashboard.UIDashboard;
import mchorse.bbs_mod.ui.dashboard.panels.UIDashboardPanel;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.UIReplayList;
import mchorse.bbs_mod.ui.forms.editors.utils.UIFormRenderer;
import mchorse.bbs_mod.ui.framework.elements.input.list.UIList;
import mchorse.bbs_mod.ui.framework.elements.input.text.UITextbox;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Product asset library, online discovery, package import and native film insertion. */
public final class UIAssetBrowserPanel extends UIDashboardPanel
{
    public final UITextbox search;
    public final UITextbox localPath;
    public final UIList<AssetEntry> results;
    public final UIFormRenderer preview = new UIAssetPreview();
    public String status = "Choose Library, Sketchfab or Community. Import a model, then add it to your open film.";
    public AssetEntry selected;
    AssetSettings settings;
    final Path settingsPath = BBSMod.getAssetsFolder().toPath().getParent().resolve("asset-browser.json");
    private final List<AssetEntry> entries = new ArrayList<>();
    boolean online;
    boolean busy;
    String next = "";
    int generation;

    public UIAssetBrowserPanel(UIDashboard dashboard)
    {
        super(dashboard);
        try
        {
            this.settings = AssetSettings.load(this.settingsPath);
        }
        catch (Exception error)
        {
            this.settings = new AssetSettings();
            this.status = error.getMessage();
        }

        AssetBrowserView view = new AssetBrowserView(this);
        this.search = view.search;
        this.results = view.results;
        this.localPath = view.localPath;
    }

    @Override
    public void appear()
    {
        if (this.entries.isEmpty()) this.library();
    }

    public void library()
    {
        if (this.busy) return;
        this.online = false;
        this.next = "";
        this.entries.clear();
        this.select(null);

        for (String model : BBSModClient.getModels().getAvailableKeys().stream().sorted().toList())
        {
            this.entries.add(AssetEntry.local(BBSMod.getAssetsFolder().toPath().resolve("models").toAbsolutePath().normalize(), model));
        }

        this.results.setList(new ArrayList<>(this.entries));
        this.resultsFilter(this.search.getText());
        this.status = this.entries.size() + " local models. Select one to preview or add to your film.";
    }

    void cycleAnimation()
    {
        AssetBrowserView.cycleAnimation(this);
    }

    void resultsFilter(String query)
    {
        if (this.results != null) this.results.filter(query);
    }

    public void select(AssetEntry entry)
    {
        this.selected = entry;
        this.preview.form = null;
        if (entry == null) return;
        if (!entry.model().isEmpty())
        {
            ModelForm form = new ModelForm();
            form.model.set(entry.model());
            this.preview.form = form;
        }
    }

    void fetch(boolean append)
    {
        if (this.busy || !this.online || (append && this.next.isEmpty())) return;
        String query = this.search.getText();
        String cursor = append ? this.next : "";
        this.run("Searching Sketchfab…", () -> AssetCatalog.sketchfab(query, cursor), page ->
        {
            if (!append)
            {
                this.entries.clear();
                this.select(null);
            }
            this.entries.addAll(page.entries());
            this.next = page.next();
            this.results.setList(new ArrayList<>(this.entries));
            this.results.filter("");
            if (!append && !this.entries.isEmpty())
            {
                this.results.setCurrent(List.of(this.entries.get(0)));
                this.select(this.entries.get(0));
            }
            this.status = this.entries.size() + " downloadable models" + (this.next.isEmpty() ? "." : "; more pages available.");
        });
    }

    void browse(String url)
    {
        if (!url.startsWith("https://") && !url.startsWith("http://"))
        {
            this.status = "Original local package: " + url;
            return;
        }
        if (!FabricLoader.getInstance().isModLoaded("rinku"))
        {
            this.status = "In-game Community browsing requires the Rinku mod for this Minecraft version.";
            return;
        }

        AssetWebBrowser.open(this.getContext(), this, url);
    }

    void importSelected()
    {
        if (this.selected == null || !this.selected.model().isEmpty() || this.busy) return;
        AssetEntry entry = this.selected;
        if (entry.id().startsWith("sketchfab:") && this.settings.sketchfabTokenFile.isBlank())
        {
            this.browse(entry.source());
            return;
        }
        this.install(null, entry);
    }

    void importLocal()
    {
        if (this.busy) return;
        try
        {
            Path path = Path.of(this.localPath.getText()).toAbsolutePath();
            AssetEntry entry = new AssetEntry("file:" + path.getFileName(), path.getFileName().toString(),
                "Local package", "See package license", path.toUri().toString(), "", "", path.getFileName().toString(), "");
            this.install(path, entry);
        }
        catch (Exception error)
        {
            this.status = "Import failed: " + error.getMessage();
        }
    }

    public void importDownload(Path path, String name, String source)
    {
        this.install(path, new AssetEntry("web:" + name, name, "See original source post",
            "See original source license", source, "", "", name, ""));
    }

    private void install(Path path, AssetEntry entry)
    {
        if (this.busy)
        {
            this.status = "An import is already running. Download remains available: " + path;
            return;
        }

        AssetSettings settings = this.settings;
        this.run("Importing package; glTF conversion may take a moment…",
            () -> AssetInstaller.install(BBSMod.getAssetsFolder().toPath().resolve("models"), path, entry, settings), ids ->
        {
            this.online = false;
            this.entries.clear();
            for (String id : ids) this.entries.add(new AssetEntry("local:" + id, id, entry.author(),
                entry.license(), entry.source(), "", "", "", id));
            this.results.setList(new ArrayList<>(this.entries));
            this.select(this.entries.get(0));
            this.status = "Imported " + ids.size() + " model folder(s). Select a model, then add it to your film.";
        });
    }

    public void addToFilm()
    {
        UIFilmPanel film = this.dashboard.getPanels().getPanel(UIFilmPanel.class);
        if (this.selected == null || this.selected.model().isEmpty())
        {
            this.status = "Import a model to the library first.";
            return;
        }
        if (film == null || film.getData() == null)
        {
            this.status = "Open or create a film first; your imported model remains in the library.";
            return;
        }
        if (BBSModClient.getModels().getModel(this.selected.model()) == null)
        {
            this.status = "Model is loading or could not be loaded. Check the preview before adding.";
            return;
        }

        ModelForm form = new ModelForm();
        form.model.set(this.selected.model());
        if (this.preview.form instanceof ModelForm preview) form.actions.set(preview.actions.get());
        this.dashboard.getPanels().setPanel(film);
        org.joml.Vector3d position = new org.joml.Vector3d(film.getCamera().getLookDirection()).mul(5D).add(film.getCamera().position);
        Replay replay = film.getData().replays.addReplay();
        replay.label.set(this.selected.title());
        replay.form.set(form);
        replay.keyframes.x.insert(0, position.x);
        replay.keyframes.y.insert(0, position.y);
        replay.keyframes.z.insert(0, position.z);
        UIReplayList list = film.replayEditor.replaysList.replays;
        list.refreshReplayList();
        list.update();
        film.replayEditor.setReplay(replay);
        list.scrollToReplay(replay);
        film.getController().createEntities();
        film.replayEditor.updateChannelsList();
        this.status = "Added " + this.selected.title() + " to " + film.getData().getId();
    }

    private <T> void run(String message, Work<T> work, java.util.function.Consumer<T> done)
    {
        AssetBrowserJobs.run(this, message, work, done);
    }

    interface Work<T> { T get() throws Exception; }

}
