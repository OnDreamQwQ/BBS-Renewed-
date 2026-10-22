package mchorse.bbs_mod.film.capture;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.data.types.BaseType;
import mchorse.bbs_mod.film.Recorder;
import mchorse.bbs_mod.film.replays.ReplayZustaende;
import mchorse.bbs_mod.morphing.Morph;
import mchorse.bbs_mod.network.ClientNetwork;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.utils.clips.Clips;
import net.minecraft.client.Minecraft;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Menu time continues while the integrated server and player simulation remain paused. */
public final class GuiRecordingClock
{
    record Gap(int sourceTick, int duration) {}
    record Take(String film, int replay, int start) {}
    private static final Map<Take, ArrayDeque<List<Gap>>> PENDING = new HashMap<>();
    private static Recorder active;
    private static List<Gap> gaps;
    private static long pauseStart;
    private static int pauseAdded, inserted;

    private GuiRecordingClock() {}

    static void begin(Recorder recorder)
    {
        active = recorder;
        gaps = new ArrayList<>();
        pauseStart = 0;
        pauseAdded = inserted = 0;
    }

    static void frame(Recorder recorder)
    {
        if (active != recorder) throw new IllegalStateException("Pause clock belongs to a different take");
        if (!Minecraft.getInstance().isPaused())
        {
            pauseStart = 0;
            pauseAdded = 0;
            return;
        }
        if (pauseStart == 0)
        {
            pauseStart = System.nanoTime();
            gaps.add(new Gap(recorder.tick - inserted, 0));
        }
        long elapsedTicks = (System.nanoTime() - pauseStart) / 50_000_000L;
        if (elapsedTicks > Integer.MAX_VALUE - recorder.tick) throw new IllegalStateException("Paused recording is too long");
        int add = (int) elapsedTicks - pauseAdded;
        if (add <= 0) return;
        snapshot(recorder);
        recorder.tick += add;
        snapshot(recorder);
        inserted += add;
        pauseAdded += add;
        Gap previous = gaps.getLast();
        gaps.set(gaps.size() - 1, new Gap(previous.sourceTick(), pauseAdded));
    }

    private static void snapshot(Recorder recorder)
    {
        var player = Minecraft.getInstance().player;
        var morph = Morph.getMorph(player);
        recorder.keyframes.record(recorder.tick, morph.entity, null);
        ReplayZustaende.recordExperienceDisplayAge(recorder.keyframes, recorder.tick,
            player.tickCount - player.experienceDisplayStartTick);
        for (var mob : recorder.mobs) mob.keyframes.record(recorder.tick, mob.entity, null);
    }

    static void finish(Recorder recorder)
    {
        if (active != recorder) return;
        if (!recorder.hasNotStarted() && recorder.tick >= recorder.aufnahmeAb) frame(recorder);
        if (ClientNetwork.isIsBBSModOnServer())
            PENDING.computeIfAbsent(new Take(recorder.film.getId(), recorder.exception, recorder.initialTick),
                ignored -> new ArrayDeque<>()).addLast(List.copyOf(gaps));
        active = null;
        gaps = null;
    }

    /** Consume every ordered server response, including when the editor has changed films. */
    public static void deliver(UIFilmPanel panel, String filmId, int replayId, int tick, BaseType data)
    {
        Take key = new Take(filmId, replayId, tick);
        ArrayDeque<List<Gap>> queue = PENDING.get(key);
        List<Gap> pauses = queue == null || queue.isEmpty() ? List.of() : queue.removeFirst();
        if (queue != null && queue.isEmpty()) PENDING.remove(key);
        if (!pauses.isEmpty())
        {
            Clips actions = new Clips("", BBSMod.getFactoryActionClips());
            actions.fromData(data);
            for (var clip : actions.get())
            {
                int source = tick + clip.tick.get();
                int start = map(source, pauses, true), end = map(source + clip.duration.get(), pauses, false);
                clip.tick.set(start - tick);
                clip.duration.set(Math.max(1, end - start));
            }
            data = actions.toData();
        }
        panel.receiveActions(filmId, replayId, tick, data);
    }

    private static int map(int source, List<Gap> pauses, boolean includeBoundary)
    {
        int result = source;
        for (Gap gap : pauses)
            if (source > gap.sourceTick() || includeBoundary && source == gap.sourceTick())
                result = Math.addExact(result, gap.duration());
        return result;
    }
}
