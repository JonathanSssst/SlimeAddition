package dev.slimeaddition;

import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.tooltip.TooltipComponent;
import net.minecraft.text.Text;

import java.util.List;
import java.util.Map;

/** One batch, drawn in exported slot order when the workstation has a known grid. */
final class RecipeGrid implements TooltipComponent {
    private final String output;
    private final long yield;
    private final ItemIcons icons;
    private final List<RecipeCatalog.Cell> unordered;
    private final RecipeCatalog.Layout layout;
    private final int columns, rows, step;

    RecipeGrid(String output, Planner.Recipe recipe, RecipeCatalog.Layout layout,
               ItemIcons icons, int width, int maxHeight) {
        this.output = output;
        this.yield = recipe.yield();
        this.icons = icons;
        this.layout = layout;
        unordered = layout == null ? recipe.ingredients().entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> new RecipeCatalog.Cell(entry.getKey(), entry.getValue())).toList() : List.of();
        columns = layout == null ? Math.min(Math.max(1, (width - 36) / 20), Math.min(6, unordered.size())) : layout.columns();
        rows = layout == null ? Math.max(1, Math.min(Math.ceilDiv(unordered.size(), columns), (maxHeight - 25) / 18))
                : layout.columns();
        step = Math.clamp(Math.min((width - 32) / (columns + 1), (maxHeight - 15) / rows), 14, 24);
    }

    String title() {
        return layout == null ? "单批用料 · 无摆放数据" : "单批摆放  " + columns + "×" + columns;
    }

    @Override public int getHeight(TextRenderer font) {
        return rows * step + (omitted() > 0 ? 12 : 0) + 3;
    }

    @Override public int getWidth(TextRenderer font) {
        return (columns + 1) * step + 18;
    }

    private int omitted() { return Math.max(0, unordered.size() - rows * columns); }

    private RecipeCatalog.Cell cell(int i) {
        return layout == null ? i < unordered.size() ? unordered.get(i) : null : layout.cells().get(i).orElse(null);
    }

    @Override public void drawItems(TextRenderer font, int x, int y, int width, int height, DrawContext context) {
        draw(font, context, x, y);
    }

    void draw(TextRenderer font, DrawContext c, int x, int y) {
        for (int i = 0; i < rows * columns; i++) {
            int xx = x + i % columns * step, yy = y + i / columns * step;
            RecipeCatalog.Cell ingredient = cell(i);
            drawCell(font, c, xx, yy, ingredient == null ? "" : ingredient.item(), ingredient == null ? 0 : ingredient.count(), false);
        }
        int outputX = x + columns * step + 17, outputY = y + (rows - 1) * step / 2;
        c.drawText(font, "→", outputX - 13, outputY + (step - 8) / 2, GuiStyle.ACCENT, false);
        drawCell(font, c, outputX, outputY, output, yield, true);
        if (omitted() > 0)
            c.drawText(font, "另有 " + omitted() + " 种材料", x, y + rows * step + 2, GuiStyle.MUTED, false);
    }

    private void drawCell(TextRenderer font, DrawContext c, int x, int y, String id, long count, boolean result) {
        c.fill(x, y, x + step - 1, y + step - 1, result ? GuiStyle.ACCENT : GuiStyle.BORDER);
        c.fill(x + 1, y + 1, x + step - 2, y + step - 2, GuiStyle.STRIPE);
        if (id.isEmpty()) return;
        int size = Math.min(16, step - 4);
        icons.draw(c, id, x + (step - size) / 2, y + (step - size) / 2, size);
        if (count > 1) {
            String n = Long.toString(count);
            int room = step - 4;
            if (font.getWidth(n) > room) n = font.trimToWidth(n, room - 5) + "…";
            c.drawText(font, n, x + step - 3 - font.getWidth(n), y + step - 10, GuiStyle.TEXT, true);
        }
    }

    RecipeCatalog.Cell hovered(int x, int y, int mx, int my) {
        if (mx < x || my < y || mx >= x + columns * step || my >= y + rows * step) return null;
        return cell((my - y) / step * columns + (mx - x) / step);
    }
}
