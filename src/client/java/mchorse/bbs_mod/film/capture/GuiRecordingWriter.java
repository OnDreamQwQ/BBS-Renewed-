package mchorse.bbs_mod.film.capture;

import com.google.gson.Gson;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.graphics.GpuReadback;
import mchorse.bbs_mod.utils.resources.Pixels;
import org.lwjgl.system.MemoryUtil;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/** One serial encoder per take, bounded GPU/CPU ownership and explicit completion. */
final class GuiRecordingWriter
{
    private static final java.util.Set<String> SAVING = java.util.concurrent.ConcurrentHashMap.newKeySet();
    record Sample(float tick, String file, String backdrop, int blur, double mouseX, double mouseY) {}
    record Index(int width, int height, List<Sample> samples) {}
    final String source = "recorded_gui/" + UUID.randomUUID();
    private final Path directory = BBSMod.getAssetsPath(source).toPath();
    private final ExecutorService encoder = Executors.newSingleThreadExecutor(task ->
    {
        Thread thread = new Thread(task, "bbs-menu-encoder");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicInteger pending = new AtomicInteger();
    private final List<Sample> samples = java.util.Collections.synchronizedList(new ArrayList<>());
    private final GuiFrameStorage images = new GuiFrameStorage();
    private final List<CompletableFuture<Void>> writes = new ArrayList<>();
    private int width, height;
    private boolean closed;
    private volatile Throwable failure;
    private int gpuPending;
    private volatile long maxEncodeNanos;

    GuiRecordingWriter()
    {
        try
        {
            Files.createDirectories(directory);
            var screen = net.minecraft.client.Minecraft.getInstance().gui.screen();
            Files.writeString(directory.resolve("title.txt"), screen == null ? "Recorded menu" : screen.getTitle().getString());
        }
        catch (Exception error) { throw new IllegalStateException("Cannot create recorded menu folder", error); }
        SAVING.add(source);
    }

    int frameCount() { return samples.size(); }
    static boolean isSaving(String source) { return SAVING.contains(source); }

    void capture(GuiPassCapture.Frame frame, float tick)
    {
        if (closed) throw new IllegalStateException("Menu writer is closed");
        if (failure != null) throw new IllegalStateException("Menu recording failed", failure);
        long bytesPerFrame = (long) frame.width() * frame.height() * 4L;
        if ((pending.get() + 2L) * bytesPerFrame > 128L * 1024 * 1024)
            throw new IllegalStateException("Menu capture exceeded 128 MiB: GPU " + gpuPending
                + ", encoder " + (pending.get() - gpuPending) + ", slowest encode " + maxEncodeNanos / 1_000_000 + " ms");
        if (!samples.isEmpty() && (width != frame.width() || height != frame.height()))
            throw new IllegalStateException("Menu dimensions changed inside one recording clip");
        width = frame.width();
        height = frame.height();
        String file = String.format("%08d.png", samples.size()), backdrop = String.format("%08d-bg.png", samples.size());
        int index = samples.size();
        int radius = frame.blur() ? net.minecraft.client.Minecraft.getInstance().gameRenderer.gameRenderState().optionsRenderState.menuBackgroundBlurriness : 0;
        samples.add(new Sample(tick, file, frame.backdrop() == null ? null : backdrop, radius, frame.mouseX() / width, frame.mouseY() / height));
        save(frame.texture(), file, index, false);
        if (frame.backdrop() != null) save(frame.backdrop(), backdrop, index, true);
    }

    private void save(com.mojang.renderpearl.api.textures.GpuTexture texture, String file, int index, boolean backdrop)
    {
        CompletableFuture<Void> done = new CompletableFuture<>();
        writes.add(done);
        pending.incrementAndGet();
        gpuPending++;
        try
        {
        GpuReadback.requestRaw(texture, new GpuReadback.Region(0, 0, width, height)).whenReady(raw ->
        {
            gpuPending--;
            encoder.execute(() ->
            {
                long started = System.nanoTime();
                ByteBuffer rgba = null;
                Pixels pixels = null;
                try (raw)
                {
                    rgba = raw.rgba8(GpuReadback.Origin.TOP_LEFT);
                    straight(rgba, width * height);
                    pixels = new Pixels(rgba, width, height);
                    rgba = null;
                    String actual = this.images.write(pixels, directory.resolve(file)).getFileName().toString();
                    Sample sample = this.samples.get(index);
                    this.samples.set(index, new Sample(sample.tick(), backdrop ? sample.file() : actual,
                        backdrop ? actual : sample.backdrop(), sample.blur(), sample.mouseX(), sample.mouseY()));
                    done.complete(null);
                }
                catch (Throwable error) { failure = error; done.completeExceptionally(error); }
                finally
                {
                    if (rgba != null) MemoryUtil.memFree(rgba);
                    if (pixels != null) pixels.delete();
                    pending.decrementAndGet();
                    maxEncodeNanos = Math.max(maxEncodeNanos, System.nanoTime() - started);
                }
            });
        }, error -> { failure = error; gpuPending--; pending.decrementAndGet(); done.completeExceptionally(error); });
        }
        catch (Throwable error) { failure = error; gpuPending--; pending.decrementAndGet(); done.completeExceptionally(error); throw error; }
    }

    private static int straight(int color, int alpha)
    {
        return alpha == 0 ? 0 : Math.min(255, (color * 255 + alpha / 2) / alpha);
    }

    private static void straight(ByteBuffer rgba, int count)
    {
        var words = rgba.duplicate().order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer();
        int[] pixels = new int[count];
        words.get(pixels);
        for (int i = 0; i < count; i++)
        {
            int value = pixels[i], alpha = value >>> 24;
            if (alpha == 255) continue;
            pixels[i] = alpha == 0 ? 0 : alpha << 24 | straight(value & 255, alpha)
                | straight(value >>> 8 & 255, alpha) << 8 | straight(value >>> 16 & 255, alpha) << 16;
        }
        words.position(0);
        words.put(pixels);
    }

    CompletableFuture<Void> finish()
    {
        if (closed) throw new IllegalStateException("Menu writer already closed");
        closed = true;
        if (samples.isEmpty())
        {
            SAVING.remove(source);
            encoder.shutdown();
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new)).thenRun(() ->
        {
            try
            {
                var temporary = directory.resolve("index.json.tmp");
                Files.writeString(temporary, new Gson().toJson(new Index(width, height, List.copyOf(samples))));
                try { Files.move(temporary, directory.resolve("index.json"), java.nio.file.StandardCopyOption.ATOMIC_MOVE); }
                catch (java.nio.file.AtomicMoveNotSupportedException unsupported)
                {
                    Files.move(temporary, directory.resolve("index.json"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            }
            catch (Exception error) { throw new IllegalStateException("Cannot save recorded menu index", error); }
        }).whenComplete((unused, error) -> { SAVING.remove(source); encoder.shutdown(); });
    }
}
