package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.resources.Link;
import mchorse.bbs_mod.utils.clips.Clip;
import mchorse.bbs_mod.utils.clips.Clips;
import mchorse.bbs_mod.camera.clips.ClipFactoryData;
import mchorse.bbs_mod.utils.factory.MapFactory;
import mchorse.bbs_mod.ui.utils.icons.Icons;
import java.util.ArrayList;

/** Client visual recordings and server gameplay actions have separate replacement ownership. */
public final class RecordedPlayerActions
{
    private RecordedPlayerActions() {}

    public static MapFactory<Clip, ClipFactoryData> register(MapFactory<Clip, ClipFactoryData> factory)
    {
        if (factory == null) return null;
        synchronized (factory)
        {
            if (factory.getTypeClass(Link.bbs("recorded_menu")) == null)
                factory.register(Link.bbs("recorded_menu"), GuiRecordingClip.class, new ClipFactoryData(Icons.FILM, 0x66bbdd));
            if (factory.getTypeClass(Link.bbs("player_view")) == null)
                factory.register(Link.bbs("player_view"), PlayerViewClip.class, new ClipFactoryData(Icons.FILM, 0x88cc77));
            if (factory.getTypeClass(Link.bbs("recorded_hud")) == null)
                factory.register(Link.bbs("recorded_hud"), HudRecordingClip.class, new ClipFactoryData(Icons.FILM, 0xccbb77));
        }
        return factory;
    }

    public static void mergeServer(Clips target, Clips incoming, int tick)
    {
        var visual = new ArrayList<Clip>();
        for (Clip clip : target.get())
            if ((clip instanceof GuiRecordingClip || clip instanceof PlayerViewClip
                || clip instanceof SwipeActionClip swipe && swipe.recorded().recorded.get()) && clip.tick.get() >= tick) visual.add(clip);
        if (visual.stream().anyMatch(c -> c instanceof SwipeActionClip))
            for (Clip clip : java.util.List.copyOf(incoming.get()))
                if (clip instanceof SwipeActionClip) incoming.remove(clip);
        target.copyOver(incoming, tick);
        for (Clip clip : visual) target.addClip(clip);
        target.sortLayers();
    }

    public static void replaceMenus(Clips target, java.util.List<GuiRecordingClip> incoming, int start)
    {
        for (Clip old : java.util.List.copyOf(target.get()))
        {
            if (!(old instanceof GuiRecordingClip) || old instanceof HudRecordingClip) continue;
            if (old.tick.get() >= start) target.remove(old);
            else if (old.tick.get() + old.duration.get() > start) old.duration.set(start - old.tick.get());
        }
        for (var clip : incoming)
        {
            Clip copy = clip.copy();
            copy.layer.set(target.findFreeLayer(copy));
            target.addClip(copy);
        }
    }
}
