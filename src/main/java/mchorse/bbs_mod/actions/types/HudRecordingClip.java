package mchorse.bbs_mod.actions.types;

import mchorse.bbs_mod.settings.values.core.ValueGroup;
import mchorse.bbs_mod.settings.values.core.*;
import mchorse.bbs_mod.settings.values.numeric.*;
import mchorse.bbs_mod.utils.clips.Clip;

/** Text stays editable; source frames contain only the remaining native GUI commands. */
public final class HudRecordingClip extends GuiRecordingClip
{
    public final ValueString kind = new ValueString("kind", "hud");
    public final ValueFloat rotation = new ValueFloat("rotation", 0F);
    public final ValueList<Text> texts = new ValueList<>("texts")
    {
        @Override protected Text create(String id) { return new Text(id); }
    };

    public HudRecordingClip()
    {
        add(kind);
        add(rotation);
        add(texts);
        blur.set(0F);
    }

    @Override protected Clip create() { return new HudRecordingClip(); }

    public static final class Text extends ValueGroup
    {
        public final ValueString original = new ValueString("original", "");
        public final ValueString text = new ValueString("text", "");
        public final ValueInt color = new ValueInt("color", 0xffffffff);
        public final ValueBoolean recordedColor = new ValueBoolean("recorded_color", true);
        public final ValueLink font = new ValueLink("font", null);
        public final ValueInt fontSize = new ValueInt("font_size", 9, 4, 96);

        public Text(String id)
        {
            super(id);
            add(original);
            add(text);
            add(color);
            add(recordedColor);
            add(font);
            add(fontSize);
        }
    }
}
