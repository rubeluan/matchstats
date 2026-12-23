package com.matchstats;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** Searchable grid of every item in the game; clicking one picks it and goes back. */
public class ItemPickerScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int SLOT_BACKGROUND = 0x80000000;
    private static final int HOVER = 0x80FFFFFF;
    private static final int SCROLLBAR = 0x80FFFFFF;
    private static final int CELL = 18;
    private static final int GRID_TOP = 52;

    private record Entry(String id, String searchText, ItemStack stack) {}

    private final Screen parent;
    private final Consumer<String> onPick;
    private final List<Entry> all = new ArrayList<>();
    private List<Entry> shown = List.of();
    private String query = "";
    private EditBox search;
    private int columns, visibleRows, gridLeft;
    private int scrollRow;

    /** onPick gets the item's id, e.g. "minecraft:mace". */
    public ItemPickerScreen(Screen parent, Consumer<String> onPick) {
        super(Component.literal("Choose an Icon"));
        this.parent = parent;
        this.onPick = onPick;
    }

    @Override
    protected void init() {
        if (all.isEmpty()) {
            for (Item item : BuiltInRegistries.ITEM) {
                ItemStack stack = Preset.stackOf(item);
                if (stack.isEmpty()) continue; // air, or items not loaded yet
                String id = BuiltInRegistries.ITEM.getKey(item).toString();
                all.add(new Entry(id, (stack.getHoverName().getString() + " " + id).toLowerCase(Locale.ROOT), stack));
            }
        }
        columns = Math.max(1, Math.min(18, (width - 40) / CELL));
        visibleRows = Math.max(1, (height - 36 - GRID_TOP) / CELL);
        gridLeft = width / 2 - columns * CELL / 2;

        search = new EditBox(font, width / 2 - 100, 26, 200, 20, Component.literal("Search"));
        search.setHint(Component.literal("Search items..."));
        search.setValue(query);
        search.setResponder(value -> {
            query = value;
            scrollRow = 0;
            filter();
        });
        addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
                .bounds(width / 2 - 50, height - 28, 100, 20)
                .build());
        filter();
    }

    @Override
    protected void setInitialFocus() {
        setInitialFocus(search);
    }

    private void filter() {
        String wanted = query.toLowerCase(Locale.ROOT).trim();
        shown = all.stream().filter(entry -> entry.searchText().contains(wanted)).toList();
        scrollRow = Math.max(0, Math.min(scrollRow, maxScrollRow()));
    }

    private int maxScrollRow() {
        return Math.max(0, (shown.size() + columns - 1) / columns - visibleRows);
    }

    /** The item under the mouse, or null. */
    private Entry entryAt(double mouseX, double mouseY) {
        if (mouseX < gridLeft || mouseX >= gridLeft + columns * CELL
                || mouseY < GRID_TOP || mouseY >= GRID_TOP + visibleRows * CELL) return null;
        int column = (int) (mouseX - gridLeft) / CELL;
        int row = (int) (mouseY - GRID_TOP) / CELL;
        int index = (scrollRow + row) * columns + column;
        return index < shown.size() ? shown.get(index) : null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        Entry entry = event.button() == 0 ? entryAt(event.x(), event.y()) : null;
        if (entry != null) {
            onPick.accept(entry.id());
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (scrollY == 0) return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
        int rows = (int) Math.signum(scrollY) * Math.max(1, (int) Math.abs(scrollY));
        scrollRow = Math.max(0, Math.min(maxScrollRow(), scrollRow - rows));
        return true;
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(font, title, width / 2, 10, WHITE);

        if (shown.isEmpty()) {
            g.centeredText(font, all.isEmpty() ? "Join a world or server first to choose an icon." : "No items found.",
                    width / 2, GRID_TOP + 20, GRAY);
            return;
        }

        g.fill(gridLeft - 1, GRID_TOP - 1, gridLeft + columns * CELL + 1, GRID_TOP + visibleRows * CELL + 1, SLOT_BACKGROUND);
        Entry hovered = entryAt(mouseX, mouseY);
        int first = scrollRow * columns;
        for (int i = first; i < Math.min(shown.size(), first + visibleRows * columns); i++) {
            Entry entry = shown.get(i);
            int x = gridLeft + ((i - first) % columns) * CELL;
            int y = GRID_TOP + ((i - first) / columns) * CELL;
            if (entry == hovered) g.fill(x, y, x + CELL, y + CELL, HOVER);
            g.item(entry.stack(), x + 1, y + 1);
        }

        int max = maxScrollRow();
        if (max > 0) {
            int viewHeight = visibleRows * CELL;
            int barHeight = Math.max(12, viewHeight * visibleRows / (visibleRows + max));
            int barY = GRID_TOP + (viewHeight - barHeight) * scrollRow / max;
            int barX = gridLeft + columns * CELL + 4;
            g.fill(barX, barY, barX + 2, barY + barHeight, SCROLLBAR);
        }
        if (hovered != null) g.setTooltipForNextFrame(font, hovered.stack().getHoverName(), mouseX, mouseY);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
