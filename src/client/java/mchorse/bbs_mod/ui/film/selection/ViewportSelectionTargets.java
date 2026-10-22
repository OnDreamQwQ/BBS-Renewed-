package mchorse.bbs_mod.ui.film.selection;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.film.replays.ReplayListEntry;
import mchorse.bbs_mod.ui.film.replays.UIReplayList;
import mchorse.bbs_mod.ui.film.replays.UIReplaysEditor;
import mchorse.bbs_mod.ui.framework.elements.input.keyframes.factories.UIPoseKeyframeFactory;
import mchorse.bbs_mod.ui.utils.Gizmo;
import mchorse.bbs_mod.utils.Pair;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Rectangle hits enter the native selection, so existing transforms and Undo keep owning edits. */
final class ViewportSelectionTargets
{
    private ViewportSelectionTargets() {}

    static void replays(UIFilmPanel panel, Set<Integer> hits, Map<Integer, Pair<Form, String>> map, boolean subtract)
    {
        UIReplayList list = panel.replayEditor.replaysList.replays;
        List<Replay> replays = panel.getData().replays.getList();
        Replay active = panel.replayEditor.getReplay();
        Set<Integer> selected = new LinkedHashSet<>(list.getCurrentIndices());
        Map<Replay, Integer> rows = new IdentityHashMap<>();
        List<ReplayListEntry> entries = list.getList();
        for (int i = 0; i < entries.size(); i++) if (entries.get(i).isReplay()) rows.put(entries.get(i).replay, i);
        for (int id : hits)
        {
            Pair<Form, String> pair = map.get(id);
            if (pair == null || pair.a == null) continue;
            int index = id - Gizmo.STENCIL_MAX - 1;
            Replay replay = index >= 0 && index < replays.size() ? replays.get(index) : active;
            Integer row = rows.get(replay);
            if (row == null) continue;
            if (subtract) selected.remove(row);
            else selected.add(row);
        }
        list.getCurrentIndices().clear();
        list.getCurrentIndices().addAll(selected);
        if (active == null || !rows.containsKey(active) || !selected.contains(rows.get(active)))
            active = list.getSelectedReplayFirst();
        panel.replayEditor.setReplay(active, false, UIReplaysEditor.OrbitReaction.KEEP);
    }

    static void bones(UIFilmPanel panel, Set<Integer> hits, Map<Integer, Pair<Form, String>> map,
        boolean subtract, int widgetStart)
    {
        List<Pair<Form, String>> picked = new ArrayList<>();
        hits.stream().sorted().forEach(id ->
        {
            Pair<Form, String> pair = map.get(id);
            if ((widgetStart <= 0 || id >= widgetStart) && pair != null && pair.a != null && pair.b != null && !pair.b.isEmpty()) picked.add(pair);
        });
        if (picked.isEmpty()) return;
        Set<String> selected = new LinkedHashSet<>();
        if (panel.replayEditor.keyframeEditor.editor instanceof UIPoseKeyframeFactory previous)
            selected.addAll(previous.poseEditor.groups.list.getCurrent());
        Pair<Form, String> first = picked.get(0);
        int tick = panel.getCursor();
        panel.replayEditor.pickForm(first.a, first.b);
        panel.setCursor(tick);
        if (!(panel.replayEditor.keyframeEditor.editor instanceof UIPoseKeyframeFactory factory))
            throw new IllegalStateException("Viewport bone selection did not resolve to a pose editor");
        for (Pair<Form, String> pair : picked)
        {
            if (pair.a != first.a || !factory.poseEditor.hasBone(pair.b)) continue;
            if (subtract) selected.remove(pair.b);
            else selected.add(pair.b);
        }
        selected.removeIf(bone -> !factory.poseEditor.hasBone(bone));
        factory.poseEditor.selectBones(new ArrayList<>(selected));
    }
}
