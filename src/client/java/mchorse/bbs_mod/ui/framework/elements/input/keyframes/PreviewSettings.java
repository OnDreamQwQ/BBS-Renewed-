package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.BBSMod;
import mchorse.bbs_mod.settings.values.numeric.ValueBoolean;
import mchorse.bbs_mod.ui.utils.icons.Icons;

public final class PreviewSettings
{
    private static ValueBoolean details;

    private PreviewSettings() {}

    public static boolean details()
    {
        if (details == null)
        {
            BBSMod.setupConfig(Icons.POSE, "keyframe_preview", BBSMod.getSettingsPath("keyframe_preview.json"), builder ->
            {
                builder.category("framing");
                details = builder.getBoolean("changed_details", true);
            });
        }
        return details.get();
    }
}
