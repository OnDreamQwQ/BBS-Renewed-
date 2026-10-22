package mchorse.bbs_mod.ui.film.clips.actions;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.actions.types.GuiRecordingClip;
import mchorse.bbs_mod.l10n.keys.IKey;
import mchorse.bbs_mod.ui.film.clips.UIClip;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIOverlay;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIStringOverlayPanel;
import mchorse.bbs_mod.ui.framework.elements.overlay.UIMessageOverlayPanel;
import java.nio.file.Files;
import java.util.LinkedHashMap;

/** Offers completed captures with human-readable names. */
final class RecordedMenuSourcePicker
{
    private RecordedMenuSourcePicker() {}

    static void open(UIClip<GuiRecordingClip> owner)
    {
        var sources = new LinkedHashMap<String, String>();
        var root = BBSMod.getAssetsPath("recorded_gui").toPath();
        try
        {
            if (Files.isDirectory(root))
                try (var directories = Files.list(root))
                {
                    for (var directory : directories.filter(Files::isDirectory).toList())
                    {
                        var index = directory.resolve("index.json");
                        if (!Files.isRegularFile(index) || Files.exists(directory.resolve("text-frames.json"))) continue;
                        var titleFile = directory.resolve("title.txt");
                        String title = Files.isRegularFile(titleFile) ? Files.readString(titleFile).lines().collect(java.util.stream.Collectors.joining(" ")) : "Recorded menu";
                        String date = java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                            .withZone(java.time.ZoneId.systemDefault()).format(Files.getLastModifiedTime(index).toInstant());
                        String label = title + " · " + date;
                        if (sources.containsKey(label)) label += " #" + (sources.size() + 1);
                        sources.put(label, "recorded_gui/" + directory.getFileName());
                    }
                }
            if (sources.isEmpty())
            {
                UIOverlay.addOverlay(owner.getContext(), new UIMessageOverlayPanel(IKey.constant("Recorded menus"),
                    IKey.constant("Record a replay with an open menu first.")));
                return;
            }
            String current = sources.entrySet().stream().filter(e -> e.getValue().equals(owner.clip.source.get()))
                .map(java.util.Map.Entry::getKey).findFirst().orElse("");
            var picker = new UIStringOverlayPanel(IKey.constant("Recorded menus"), false, sources.keySet(),
                label -> owner.editor.editMultiple(owner.clip.source, value -> value.set(sources.get(label))));
            UIOverlay.addOverlay(owner.getContext(), picker.set(current));
        }
        catch (Exception error) { owner.getContext().notifyError(IKey.constant("Cannot list recorded menus: " + error.getMessage())); }
    }
}
