package mchorse.bbs_mod.ui.assets;

import de.keksuccino.rinku.Rinku;
import de.keksuccino.rinku.RinkuBrowser;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlayPanel;
import mchorse.bbs_mod.ui.texturstudio.UIBrowserFlaeche;
import net.minecraft.client.Minecraft;
import org.cef.browser.CefBrowser;
import org.cef.callback.CefBeforeDownloadCallback;
import org.cef.callback.CefDownloadItem;
import org.cef.callback.CefDownloadItemCallback;
import org.cef.handler.CefDownloadHandlerAdapter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Normal website browsing; Discord account credentials remain inside Chromium. */
public final class AssetWebBrowser extends UIOverlayPanel
{
    private static final Map<CefBrowser, AssetWebBrowser> BROWSERS = new ConcurrentHashMap<>();
    private static final Map<Integer, Path> DOWNLOADS = new ConcurrentHashMap<>();
    private static boolean registered;
    private final RinkuBrowser browser;
    private final UIAssetBrowserPanel owner;

    public static void open(UIContext context, UIAssetBrowserPanel owner, String url)
    {
        try
        {
            if (!Rinku.isInitialized() && !Rinku.initialize())
            {
                owner.status = "The browser is initializing. Try again when Rinku finishes setup.";
                return;
            }
        }
        catch (RuntimeException | LinkageError error)
        {
            owner.status = "Browser initialization failed: " + error.getMessage() + ". Check the Rinku log.";
            return;
        }

        if (!registered)
        {
            try
            {
                java.lang.reflect.Field relayField = Rinku.getClient().getClass().getDeclaredField("downloadHandlerRelay");
                relayField.setAccessible(true);
                Object relay = relayField.get(Rinku.getClient());
                java.lang.reflect.Field handlerField = relay.getClass().getDeclaredField("handler");
                handlerField.setAccessible(true);
                java.util.concurrent.atomic.AtomicReference<?> holder =
                    (java.util.concurrent.atomic.AtomicReference<?>) handlerField.get(relay);
                if (holder.get() != null) throw new IllegalStateException("Another Rinku download handler is already installed");
                Downloads downloads = new Downloads();
                Rinku.getClient().addDownloadHandler(downloads);
                if (holder.get() != downloads) throw new IllegalStateException("Rinku refused the asset download handler");
                registered = true;
            }
            catch (ReflectiveOperationException | IllegalStateException error)
            {
                owner.status = "Cannot connect browser downloads: " + error.getMessage();
                return;
            }
        }

        UIOverlay.addOverlay(context, new AssetWebBrowser(owner, url), 0.96F, 0.94F);
    }

    private AssetWebBrowser(UIAssetBrowserPanel owner, String url)
    {
        super(IKey.raw("Assets — sign in on the original site, then download a model"));
        this.owner = owner;
        this.browser = Rinku.createBrowser(url, false, 1280, 720);
        BROWSERS.put(this.browser, this);
        UIBrowserFlaeche surface = new UIBrowserFlaeche(this.browser);
        surface.full(this.content);
        this.content.add(surface);
        this.onClose(event ->
        {
            BROWSERS.remove(this.browser);
            this.browser.close(true);
        });
    }

    private static final class Downloads extends CefDownloadHandlerAdapter
    {
        @Override
        public boolean onBeforeDownloadWithDecision(CefBrowser browser, CefDownloadItem item,
            String suggested, CefBeforeDownloadCallback callback)
        {
            AssetWebBrowser window = BROWSERS.get(browser);
            if (window == null) return false;
            String name = Path.of(suggested).getFileName().toString();

            if (!AssetInstaller.supported(name) && !name.toLowerCase(java.util.Locale.ROOT).endsWith(".zip"))
            {
                Minecraft.getInstance().execute(() -> window.owner.status = "Unsupported download: " + name + ". Choose a model or ZIP package.");
                return false;
            }

            try
            {
                Path folder = BBSMod.getAssetsFolder().toPath().getParent().resolve("asset-downloads");
                folder = folder.resolve(UUID.randomUUID().toString());
                Files.createDirectories(folder);
                Path file = folder.resolve(name.replaceAll("[^A-Za-z0-9_.-]", "_"));
                DOWNLOADS.put(item.getId(), file);
                callback.Continue(file.toString(), false);
                return true;
            }
            catch (Exception error)
            {
                Minecraft.getInstance().execute(() -> window.owner.status = "Cannot save asset download: " + error.getMessage());
                return false;
            }
        }

        @Override
        public void onDownloadUpdated(CefBrowser browser, CefDownloadItem item, CefDownloadItemCallback callback)
        {
            AssetWebBrowser window = BROWSERS.get(browser);
            Path file = DOWNLOADS.get(item.getId());
            if (file == null) return;
            if (item.getReceivedBytes() > 512L * 1024L * 1024L) callback.cancel();

            if (item.isComplete())
            {
                DOWNLOADS.remove(item.getId());
                String source = browser.getURL();
                String name = item.getSuggestedFileName();
                Minecraft.getInstance().execute(() ->
                {
                    if (window != null)
                    {
                        window.close();
                        window.owner.importDownload(file, name, source);
                    }
                });
            }
            else if (item.isCanceled() || item.isInterrupted())
            {
                DOWNLOADS.remove(item.getId());
                int reason = item.getInterruptReasonValue();
                Minecraft.getInstance().execute(() ->
                {
                    if (window != null) window.owner.status = "Asset download canceled/interrupted: " + reason;
                });
            }
        }
    }
}
