package mchorse.bbs_mod.ui.framework.elements.input.keyframes;

import mchorse.bbs_mod.forms.FormUtilsClient;
import mchorse.bbs_mod.forms.forms.Form;
import mchorse.bbs_mod.ui.framework.UIContext;
import mchorse.bbs_mod.ui.framework.elements.utils.FontRenderer;
import mchorse.bbs_mod.ui.utils.Area;
import mchorse.bbs_mod.utils.colors.Colors;
import java.util.List;

public record PreviewLayout(List<PreviewRegions.Tile> tiles, List<String> caption, int columns,
                            int cell, int rowHeight, int width, int height)
{
    public static PreviewLayout of(Form form, UIContext context, String label)
    {
        return of(PreviewRegions.get(form), context, label);
    }

    public static PreviewLayout of(List<PreviewRegions.Tile> tiles, UIContext context, String label)
    {
        FontRenderer font = context.batcher.getFont();
        if (!PreviewSettings.details()) tiles = tiles.stream()
            .filter(tile -> tile.label().equals("Overview") || tile.label().equals("Pose")).toList();
        int availableWidth = Math.max(24, context.menu.width - 24);
        int columns = Math.max(1, Math.min(tiles.size(), availableWidth / 116));
        int rows = (tiles.size() + columns - 1) / columns;
        int cell = Math.min(112, availableWidth / columns - 4);
        List<String> caption = label == null ? List.of() : font.wrap(label, columns * (cell + 4) - 4);
        if (caption.size() > 4) caption = List.of(caption.get(0), caption.get(1), caption.get(2), "...");
        int captionHeight = caption.size() * (font.getHeight() + 2);
        cell = Math.max(16, Math.min(cell, (context.menu.height - 32 - captionHeight) / rows - font.getHeight() - 6));
        int width = columns * (cell + 4) - 4;
        caption = label == null ? List.of() : font.wrap(label, width);
        if (caption.size() > 4) caption = List.of(caption.get(0), caption.get(1), caption.get(2), "...");
        int rowHeight = cell + font.getHeight() + 6;
        return new PreviewLayout(tiles, caption, columns, cell, rowHeight, width,
            rows * rowHeight + caption.size() * (font.getHeight() + 2));
    }

    public void render(UIContext context, Area area)
    {
        FontRenderer font = context.batcher.getFont();
        for (int i = 0; i < this.tiles.size(); i++)
        {
            PreviewRegions.Tile tile = this.tiles.get(i);
            int x = area.x + i % this.columns * (this.cell + 4);
            int y = area.y + i / this.columns * this.rowHeight;
            PreviewRegions.orient(tile.form(), Math.round(context.mouseX * mchorse.bbs_mod.BBSModClient.getGUIScale()));
            context.batcher.clip(x, y, this.cell, this.cell, context);
            FormUtilsClient.renderUI(tile.form(), context, x, y, x + this.cell, y + this.cell);
            context.batcher.unclip(context);
            context.batcher.textShadow(font.limitToWidth(tile.label(), this.cell), x, y + this.cell + 2, Colors.WHITE);
        }
        int y = area.ey() - this.caption.size() * (font.getHeight() + 2);
        for (String line : this.caption)
        {
            context.batcher.textShadow(line, area.x, y, Colors.WHITE);
            y += font.getHeight() + 2;
        }
    }
}
