package com.davincilink;

import com.google.gson.JsonObject;
import mchorse.bbs_mod.ui.film.UIFilmPanel;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.UIElement;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.utils.colors.Colors;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Recovery copies are visible in the tab, including Free where Fusion has no UIManager. */
public final class DavinciLinkNotice
{
    private static final Map<String, String> NOTES = new HashMap<>();
    private static final Set<Integer> CAPTURED = new HashSet<>();
    private static String shown;
    private static int x, y, width, height;

    private DavinciLinkNotice() {}

    static void accept(JsonObject fields)
    {
        if (fields == null || !fields.has("film_id") || !fields.has("text")) return;
        String text = fields.get("text").getAsString();
        NOTES.put(fields.get("film_id").getAsString(), text.substring(0, Math.min(1024, text.length())));
    }

    static void render(UIElement owner, UIFilmPanel panel, UIContext context)
    {
        shown = null;
        if (panel.getData() == null) return;
        String id = panel.getData().getId();
        String text = NOTES.get(id);
        if (text == null || owner.area.w < 120) return;

        FontRenderer font = context.batcher.getFont();
        width = Math.min(700, owner.area.w - 16);
        List<String> lines = font.wrap(text, width - 56);
        x = owner.area.x + 8;
        y = owner.area.y + 8;
        height = Math.max(28, lines.size() * (font.getHeight() + 2) + 16);
        shown = id;
        context.batcher.box(x, y, x + width, y + height, Colors.A75 | 0x634c12);
        for (int i = 0; i < lines.size(); i++)
        {
            context.batcher.textCard(lines.get(i), x + 8, y + 8 + i * (font.getHeight() + 2), Colors.WHITE, Colors.A50);
        }
        context.batcher.box(x + width - 28, y + 4, x + width - 4, y + 24, Colors.A75);
        context.batcher.textCard("x", x + width - 20, y + 8, Colors.WHITE, Colors.A50);
    }

    static boolean press(UIContext context)
    {
        if (shown == null || context.mouseX < x || context.mouseX >= x + width
            || context.mouseY < y || context.mouseY >= y + height) return false;
        CAPTURED.add(context.mouseButton);
        if (context.mouseButton == 0 && context.mouseX >= x + width - 28 && context.mouseY < y + 24)
        {
            NOTES.remove(shown);
            shown = null;
        }
        return true;
    }

    static boolean release(UIContext context)
    {
        return CAPTURED.remove(context.mouseButton);
    }
}
