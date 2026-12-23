package com.matchstats;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Edits one preset: icon, name, gamemodes and what the stats screen shows. Changes save when you leave it. */
public class PresetScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GAP = 6;
    private static final int ROW = 21;
    private static final int COLUMNS = 3;
    private static final int ROWS_PER_COLUMN = 6;
    private static final int FIELDS_Y = 32;
    private static final int TOGGLES_Y = 60;

    private final Screen parent;
    private final Preset preset;
    private int left;
    private int gamemodesX;
    private int page;
    private int pageCount;
    private Button iconButton;
    private boolean confirmDelete;

    public PresetScreen(Screen parent, Preset preset) {
        super(Component.literal("Edit Preset"));
        this.parent = parent;
        this.preset = preset;
    }

    @Override
    protected void init() {
        MatchStatsConfig config = MatchStatsConfig.get();
        confirmDelete = false;
        int columnWidth = Math.min(150, (width - 2 * GAP - 16) / COLUMNS);
        int totalWidth = columnWidth * COLUMNS + GAP * (COLUMNS - 1);
        left = width / 2 - totalWidth / 2;
        int right = left + totalWidth;

        // Icon, name, gamemodes
        iconButton = addRenderableWidget(Button.builder(Component.empty(),
                        button -> minecraft.gui.setScreen(new ItemPickerScreen(this, item -> preset.icon = item)))
                .bounds(left, FIELDS_Y, 20, 20)
                .tooltip(Tooltip.create(Component.literal("Change icon")))
                .build());
        int fieldWidth = (totalWidth - 20 - 2 * GAP) / 2;
        EditBox name = new EditBox(font, left + 20 + GAP, FIELDS_Y, fieldWidth, 20, Component.literal("Name"));
        name.setMaxLength(32);
        name.setValue(preset.name);
        name.setResponder(value -> preset.name = value);
        addRenderableWidget(name);

        gamemodesX = right - fieldWidth;
        EditBox gamemodes = new EditBox(font, gamemodesX, FIELDS_Y, fieldWidth, 20, Component.literal("Gamemodes"));
        gamemodes.setMaxLength(200);
        gamemodes.setValue(preset.gamemodes);
        gamemodes.setHint(Component.literal("same as name").withStyle(ChatFormatting.DARK_GRAY));
        gamemodes.setTooltip(Tooltip.create(Component.literal(
                "Matches in these gamemodes use this preset. Separate several with commas, e.g. \"Sword, NoDebuff\". "
                        + "Leave empty to use the preset's name.")));
        gamemodes.setResponder(value -> preset.gamemodes = value);
        addRenderableWidget(gamemodes);

        // Everything the stats screen can show, a page at a time
        List<CycleButton<Boolean>> toggles = new ArrayList<>();
        toggles.add(ConfigScreen.toggle(0, 0, columnWidth, "Gear", preset.showGear, value -> preset.showGear = value));
        for (Stat stat : Stat.values()) {
            toggles.add(ConfigScreen.toggle(0, 0, columnWidth, stat.label, preset.isShown(stat), value -> preset.setShown(stat, value)));
        }
        int perPage = ROWS_PER_COLUMN * COLUMNS;
        pageCount = (toggles.size() + perPage - 1) / perPage;
        page = Math.max(0, Math.min(page, pageCount - 1));
        for (int i = page * perPage; i < Math.min(toggles.size(), (page + 1) * perPage); i++) {
            int onPage = i - page * perPage;
            CycleButton<Boolean> toggle = toggles.get(i);
            toggle.setPosition(left + (onPage / ROWS_PER_COLUMN) * (columnWidth + GAP), TOGGLES_Y + (onPage % ROWS_PER_COLUMN) * ROW);
            addRenderableWidget(toggle);
        }

        int pageY = TOGGLES_Y + ROWS_PER_COLUMN * ROW;
        Button previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> turnPage(-1))
                .bounds(left, pageY, 20, 20)
                .build());
        previous.active = page > 0;
        Button next = addRenderableWidget(Button.builder(Component.literal(">"), button -> turnPage(1))
                .bounds(right - 20, pageY, 20, 20)
                .build());
        next.active = page < pageCount - 1;
        addRenderableWidget(Button.builder(Component.literal("Show all"), button -> setAll(true))
                .bounds(left + 24, pageY, 70, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Hide all"), button -> setAll(false))
                .bounds(right - 94, pageY, 70, 20)
                .build());

        // Bottom: delete, use as default, done
        int bottomY = height - 28;
        Button delete = addRenderableWidget(Button.builder(Component.literal("Delete"), this::delete)
                .bounds(left, bottomY, columnWidth, 20)
                .build());
        delete.active = config.presets.size() > 1;
        boolean isDefault = config.defaultPreset() == preset;
        Button makeDefault = addRenderableWidget(Button.builder(
                        Component.literal(isDefault ? "Default preset ✔" : "Make default"), button -> {
                            config.defaultPresetId = preset.id;
                            rebuildWidgets();
                        })
                .bounds(left + columnWidth + GAP, bottomY, columnWidth, 20)
                .tooltip(Tooltip.create(Component.literal("The default preset is used when no preset fits a match's gamemode.")))
                .build());
        makeDefault.active = !isDefault;
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(right - columnWidth, bottomY, columnWidth, 20)
                .build());
    }

    private void turnPage(int by) {
        page += by;
        rebuildWidgets();
    }

    private void setAll(boolean shown) {
        preset.showGear = shown;
        for (Stat stat : Stat.values()) preset.setShown(stat, shown);
        rebuildWidgets();
    }

    /** Asks for a second click first. */
    private void delete(Button button) {
        if (!confirmDelete) {
            confirmDelete = true;
            button.setMessage(Component.literal("Really delete?").withStyle(ChatFormatting.RED));
            return;
        }
        MatchStatsConfig.get().presets.remove(preset);
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(font, title, width / 2, 8, WHITE);
        g.text(font, "Name", left + 20 + GAP, FIELDS_Y - 11, GRAY);
        g.text(font, "Gamemodes", gamemodesX, FIELDS_Y - 11, GRAY);
        ConfigScreen.drawIcon(g, font, preset, iconButton.getX() + 2, iconButton.getY() + 2);
        g.centeredText(font, "Page " + (page + 1) + "/" + pageCount, width / 2, TOGGLES_Y + ROWS_PER_COLUMN * ROW + 6, WHITE);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    @Override
    public void removed() {
        MatchStatsConfig.save();
    }
}
