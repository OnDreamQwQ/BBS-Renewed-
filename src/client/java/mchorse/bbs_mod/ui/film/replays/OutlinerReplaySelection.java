package mchorse.bbs_mod.ui.film.replays;

import mchorse.bbs_mod.film.replays.Replay;
import mchorse.bbs_mod.graphics.window.Window;
import mchorse.bbs_mod.ui.Keys;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.elements.UIElement;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/** The visible outliner and the native replay list share one selection. */
public final class OutlinerReplaySelection
{
    private OutlinerReplaySelection() {}

    public static void register(UIElement owner)
    {
        owner.keys().register(Keys.REPLAYS_SELECT_ALL, () ->
        {
            UIFilmPanel panel = owner.getParent(UIFilmPanel.class);
            if (panel == null) return;
            UIReplayList list = panel.replayEditor.replaysList.replays;
            list.getCurrentIndices().clear();
            List<ReplayListEntry> rows = list.getList();
            for (int i = 0; i < rows.size(); i++) if (rows.get(i).isReplay()) list.getCurrentIndices().add(i);
            Replay active = panel.replayEditor.getReplay();
            if (active == null || !selected(panel).contains(active)) active = list.getSelectedReplayFirst();
            panel.replayEditor.setReplay(active, false, UIReplaysEditor.OrbitReaction.KEEP);
            for (com.mcstudio.nano.NanoFlaeche surface : owner.getChildren(com.mcstudio.nano.NanoFlaeche.class)) surface.neuMalen();
        }).inside().active(() -> !com.mcstudio.nano.NanoTextFokus.tippt());
    }

    public static Set<Replay> selected(UIFilmPanel panel)
    {
        Set<Replay> selected = Collections.newSetFromMap(new IdentityHashMap<>());
        if (panel != null) selected.addAll(panel.replayEditor.replaysList.replays.getSelectedReplays());
        return selected;
    }

    public static void click(UIFilmPanel panel, Replay target)
    {
        UIReplayList list = panel.replayEditor.replaysList.replays;
        int index = index(list, target);
        if (index < 0) return;
        boolean extend = Window.isCtrlPressed() || Window.isShiftPressed();
        if (Window.isShiftPressed() && list.isSelected())
        {
            int first = list.getIndex();
            for (int i = Math.min(first, index); i <= Math.max(first, index); i++) list.addIndex(i);
        }
        else if (Window.isCtrlPressed()) list.toggleIndex(index);
        else list.setIndex(index);
        Replay active = list.getCurrentIndices().contains(index) ? target : list.getSelectedReplayFirst();
        panel.replayEditor.setReplay(active, false, extend ? UIReplaysEditor.OrbitReaction.KEEP : UIReplaysEditor.OrbitReaction.SWITCH);
    }

    /** Context actions keep an existing multi-selection when its row was right-clicked. */
    public static void focus(UIFilmPanel panel, Replay target)
    {
        UIReplayList list = panel.replayEditor.replaysList.replays;
        int index = index(list, target);
        if (index < 0) return;
        if (!list.getCurrentIndices().contains(index)) list.setIndex(index);
        panel.replayEditor.setReplay(target, false, UIReplaysEditor.OrbitReaction.KEEP);
    }

    private static int index(UIReplayList list, Replay replay)
    {
        List<ReplayListEntry> rows = list.getList();
        for (int i = 0; i < rows.size(); i++) if (rows.get(i).replay == replay) return i;
        return -1;
    }
}
