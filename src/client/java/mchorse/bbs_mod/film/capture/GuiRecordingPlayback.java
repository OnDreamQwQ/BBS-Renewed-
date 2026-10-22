package mchorse.bbs_mod.film.capture;

import com.google.gson.Gson;
import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.BBSModClient;
import mchorse.bbs_mod.actions.types.GuiRecordingClip;
import mchorse.bbs_mod.camera.data.Placement;
import mchorse.bbs_mod.film.Film;
import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.ui.framework.elements.utils.Batcher2D;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.clips.ClipContext;
import mchorse.bbs_mod.utils.colors.Colors;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** Pure time evaluation supports paused previews, reverse seeks, trim and export alike. */
public final class GuiRecordingPlayback
{
    private static final Map<String, GuiRecordingWriter.Index> INDEXES = new HashMap<>();
    private static final LinkedHashMap<Link, Boolean> TEXTURES = new LinkedHashMap<>(16, .75F, true);
    private static final java.util.Set<String> REPORTED = new java.util.HashSet<>();

    private GuiRecordingPlayback() {}

    static ClipContext context()
    {
        var menu = mchorse.bbs_mod.ui.framework.UIScreen.getCurrentMenu();
        if (menu instanceof mchorse.bbs_mod.ui.dashboard.UIDashboard dashboard
            && dashboard.getPanels().panel instanceof mchorse.bbs_mod.ui.film.UIFilmPanel panel)
            return panel.getRunner().getContext();
        var camera = BBSModClient.getCameraController().getCurrent();
        return camera instanceof mchorse.bbs_mod.camera.controller.CameraWorkCameraController work ? work.getContext() : null;
    }

    private static boolean visible(Film film, mchorse.bbs_mod.film.replays.Replay replay)
    {
        var recorder = BBSModClient.getFilms().getRecorder();
        return replay.enabled.get() && (recorder == null || recorder.film != film
            || recorder.exception < 0 || recorder.exception >= film.replays.getList().size()
            || film.replays.getList().get(recorder.exception) != replay);
    }

    static boolean hasMenu(ClipContext context)
    {
        if (context.clips == null || !(context.clips.getParent() instanceof Film film)) return false;
        for (var replay : film.replays.getList())
            if (visible(film, replay))
                for (var clip : replay.actions.get())
                    if (clip instanceof GuiRecordingClip && clip.enabled.get() && clip.isInside(replay.getTick(context.ticks))) return true;
        return false;
    }

    static void render(Batcher2D batcher, ClipContext context, Area area)
    {
        if (!GuiRecordingExport.active()
            && mchorse.bbs_mod.ui.framework.UIScreen.getCurrentMenu() instanceof mchorse.bbs_mod.ui.dashboard.UIDashboard) return;
        renderLayers(batcher, context, area, false);
    }

    public static void renderPreview(Batcher2D batcher, ClipContext context, Area area)
    {
        renderLayers(batcher, context, area, true);
    }

    private static void renderLayers(Batcher2D batcher, ClipContext context, Area area, boolean editor)
    {
        if (context.clips == null || !(context.clips.getParent() instanceof Film film)) return;
        HudCaptureScopes.begin("preserve/recorded", batcher.getContext());
        if (editor)
        {
            var size = mchorse.bbs_mod.utils.joml.Vectors.resize(
                mchorse.bbs_mod.BBSSettings.videoWidth.get() / (float) mchorse.bbs_mod.BBSSettings.videoHeight.get(), area.w, area.h);
            area = new Area(area.mx() - size.x / 2, area.my() - size.y / 2, size.x, size.y);
            batcher.clip(area.x, area.y, area.w, area.h, 0, 0);
        }
        try
        {
        for (var replay : film.replays.getList())
        {
            if (!visible(film, replay)) continue;
            float time = replay.getTick(context.ticks) + context.transition;
            for (var action : replay.actions.get())
            {
                if (!(action instanceof GuiRecordingClip clip) || !clip.enabled.get() || !clip.isInside((int) time)) continue;
                var view = mchorse.bbs_mod.actions.types.PlayerActionState.view(replay, time);
                if (clip instanceof mchorse.bbs_mod.actions.types.HudRecordingClip && view != null && view.clip().hideHud.get()) continue;
                try { draw(batcher, clip, time - clip.tick.get() + clip.offset.get(), area); }
                catch (Exception error)
                {
                    if (REPORTED.add(clip.source.get()))
                        org.apache.logging.log4j.LogManager.getLogger("bbs/menu-playback").error("Cannot play recorded menu {}", clip.source.get(), error);
                    batcher.text("Recorded menu unavailable: " + error.getMessage(), area.x + 8, area.y + 8, Colors.RED);
                }
            }
        }
        }
        finally
        {
            HudCaptureScopes.end("preserve/recorded", batcher.getContext());
            if (editor)
            {
                batcher.unclip(0, 0);
            }
        }
    }

    static int blur(ClipContext context)
    {
        if (context.clips == null || !(context.clips.getParent() instanceof Film film)) return 0;
        int radius = 0;
        for (var replay : film.replays.getList())
        {
            if (!visible(film, replay)) continue;
            float time = replay.getTick(context.ticks) + context.transition;
            for (var action : replay.actions.get())
                if (action instanceof GuiRecordingClip clip && clip.enabled.get() && clip.opacity.get() > 0F && clip.isInside((int) time))
                {
                    try
                    {
                        var sample = frame(clip, time - clip.tick.get() + clip.offset.get());
                        if (sample != null)
                        {
                            float strength = clip.opacity.get() * clip.envelope.factorEnabled(clip.duration.get(), time - clip.tick.get());
                            radius = Math.max(radius, Math.round((clip.blur.get() < 0F ? sample.blur() : clip.blur.get()) * strength));
                        }
                    }
                    catch (Exception error)
                    {
                        if (REPORTED.add(clip.source.get()))
                            org.apache.logging.log4j.LogManager.getLogger("bbs/menu-playback").error("Recorded menu blur unavailable", error);
                    }
                }
        }
        return radius;
    }

    private static GuiRecordingWriter.Sample frame(GuiRecordingClip clip, float tick) throws Exception
    {
        String source = clip.source.get();
        if (source.isEmpty()) return null;
        Path root = BBSMod.getAssetsPath("recorded_gui").toPath().toAbsolutePath().normalize();
        Path directory = BBSMod.getAssetsPath(source).toPath().toAbsolutePath().normalize();
        if (!directory.startsWith(root) || directory.equals(root)) throw new IllegalArgumentException("Invalid recorded menu source");
        GuiRecordingWriter.Index index = INDEXES.get(source);
        if (index == null)
        {
            Path file = directory.resolve("index.json");
            if (!Files.exists(file))
            {
                if (!GuiRecordingWriter.isSaving(source)) throw new IllegalStateException("Missing recorded menu index");
                return null;
            }
            index = new Gson().fromJson(Files.readString(file), GuiRecordingWriter.Index.class);
            if (index.width() < 1 || index.height() < 1 || index.samples() == null || index.samples().isEmpty())
                throw new IllegalStateException("Empty recorded menu");
            INDEXES.put(source, index);
        }
        var samples = index.samples();
        int left = 0, right = samples.size() - 1;
        while (left < right)
        {
            int middle = (left + right + 1) >>> 1;
            if (samples.get(middle).tick() <= tick) left = middle; else right = middle - 1;
        }
        return samples.get(left);
    }

    private static void draw(Batcher2D batcher, GuiRecordingClip clip, float tick, Area area) throws Exception
    {
        if (clip.source.get().isEmpty())
        {
            batcher.text("Choose a recorded menu source", area.x + 8, area.y + 8);
            return;
        }
        var frame = frame(clip, tick);
        if (frame == null)
        {
            batcher.text("Saving recorded menu…", area.x + 8, area.y + 8);
            return;
        }
        String source = clip.source.get();
        float opacity = clip.opacity.get() * clip.envelope.factorEnabled(clip.duration.get(), tick - clip.offset.get());
        int color = Colors.setA(Colors.WHITE, opacity);
        Placement p = clip.placement.get();
        float unit = area.h / Placement.HEIGHT;
        var index = INDEXES.get(source);
        float w = area.h * index.width() / index.height() * p.scaleX, h = area.h * p.scaleY;
        float x = area.x + area.w * p.windowX + p.offsetX * unit - w * p.anchorX;
        float y = area.y + area.h * p.windowY + p.offsetY * unit - h * p.anchorY;
        var pose = batcher.getContext().pose();
        pose.pushMatrix();
        try
        {
        if (clip instanceof mchorse.bbs_mod.actions.types.HudRecordingClip hud)
        {
            float centerX = x + w * p.anchorX, centerY = y + h * p.anchorY;
            pose.translate(centerX, centerY);
            pose.rotate((float) Math.toRadians(hud.rotation.get()));
            pose.translate(-centerX, -centerY);
        }
        if (clip.backdropFollowsMenu.get()) texture(batcher, source, frame.backdrop(), color, x, y, w, h);
        else texture(batcher, source, frame.backdrop(), color, area.x, area.y, area.w, area.h);
        texture(batcher, source, frame.file(), color,
            area.x + area.w * p.windowX + p.offsetX * unit - w * p.anchorX,
            area.y + area.h * p.windowY + p.offsetY * unit - h * p.anchorY, w, h);
        if (clip instanceof mchorse.bbs_mod.actions.types.HudRecordingClip hud)
            HudTextFrames.draw(batcher, hud, tick, opacity, x, y, w, h, index.width(), index.height());
        }
        finally { pose.popMatrix(); }
    }

    private static void texture(Batcher2D batcher, String source, String file, int color, float x, float y, float w, float h)
    {
        if (file == null) return;
        if (file == null || !file.matches("[0-9]{8}(-bg)?\\.png"))
            throw new IllegalArgumentException("Invalid recorded menu frame");
        Link link = Link.assets(source + "/" + file);
        TEXTURES.put(link, true);
        var texture = BBSModClient.getTextures().getTexture(link);
        if (texture == BBSModClient.getTextures().getError()) throw new IllegalStateException("Missing menu frame " + file);
        batcher.texturedBox(texture, color, x, y, w, h, 0, 0, texture.width, texture.height, texture.width, texture.height);
    }

    /** Extracted GUI commands keep their texture views until the GUI pass has finished. */
    public static void endFrame()
    {
        while (TEXTURES.size() > 24)
        {
            Link oldest = TEXTURES.keySet().iterator().next();
            TEXTURES.remove(oldest);
            BBSModClient.getTextures().delete(oldest);
        }
    }
}
