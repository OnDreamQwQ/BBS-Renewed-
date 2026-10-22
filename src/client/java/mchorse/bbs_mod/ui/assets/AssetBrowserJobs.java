package mchorse.bbs_mod.ui.assets;

import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;

/** Executes blocking provider/conversion work away from the game thread. */
final class AssetBrowserJobs
{
    private AssetBrowserJobs() {}

    static <T> void run(UIAssetBrowserPanel panel, String message, UIAssetBrowserPanel.Work<T> work, java.util.function.Consumer<T> done)
    {
        panel.busy = true;
        panel.status = message;
        int generation = ++panel.generation;
        CompletableFuture.supplyAsync(() ->
        {
            try { return work.get(); }
            catch (Exception error) { throw new java.util.concurrent.CompletionException(error); }
        }).whenComplete((value, failure) -> Minecraft.getInstance().execute(() ->
        {
            if (generation != panel.generation) return;
            panel.busy = false;
            if (failure == null) done.accept(value);
            else panel.status = "Failed: " + (failure.getCause() == null ? failure : failure.getCause()).getMessage();
        }));
    }
}
