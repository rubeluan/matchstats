package com.matchstats;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** The Match Stats menu, opened with the menu key or from Mod Menu. Changes save when you leave it. */
public class ConfigScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GOLD = 0xFFFFAA00;
    private static final int MAX_COLUMN_WIDTH = 150;
    private static final int GAP = 6;
    private static final int ROW = 21;
    private static final int TOP = 40;
    private static final int PRESETS_PER_PAGE = 5;

    private record PresetRow(Preset preset, Button button) {}

    private final Screen parent;
    private int columnWidth;
    private int col1, col2, col3;
    private int page;
    private int pageCount;
    private Button menuKeyButton, historyKeyButton, toggleKeyButton;
    private KeyMapping listeningFor;
    private final List<PresetRow> presetRows = new ArrayList<>();

    public ConfigScreen(Screen parent) {
        super(Component.literal("Match Stats"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        MatchStatsConfig config = MatchStatsConfig.get();
        columnWidth = Math.min(MAX_COLUMN_WIDTH, (width - 2 * GAP - 16) / 3);
        col1 = width / 2 - columnWidth * 3 / 2 - GAP;
        col2 = col1 + columnWidth + GAP;
        col3 = col2 + columnWidth + GAP;

        // Column 1: keys and general settings
        menuKeyButton = keyRow(col1, TOP, MatchStatsClient.menuKey);
        historyKeyButton = keyRow(col1, TOP + ROW, MatchStatsClient.historyKey);
        toggleKeyButton = keyRow(col1, TOP + 2 * ROW, MatchStatsClient.toggleKey);
        addRenderableWidget(toggle(col1, TOP + 3 * ROW, columnWidth, "Tracking", config.enabled, value -> {
            config.enabled = value;
            if (!value) MatchTracker.cancel();
        }));
        addRenderableWidget(toggle(col1, TOP + 4 * ROW, columnWidth, "Popup after match", config.showAfterMatch, value -> config.showAfterMatch = value));
        addRenderableWidget(new HistorySizeSlider(col1, TOP + 5 * ROW, columnWidth, config));

        // Column 2: which matches count and when they end
        addRenderableWidget(toggle(col2, TOP, columnWidth, "Kill messages", config.detectKillMessages, value -> config.detectKillMessages = value));
        addRenderableWidget(toggle(col2, TOP + ROW, columnWidth, "End on world change", config.endOnWorldChange, value -> config.endOnWorldChange = value));
        addRenderableWidget(toggle(col2, TOP + 2 * ROW, columnWidth, "Skip bots", config.ignoreBots, value -> config.ignoreBots = value));
        addRenderableWidget(toggle(col2, TOP + 3 * ROW, columnWidth, "Skip team fights", config.ignoreTeamFights, value -> config.ignoreTeamFights = value));

        // Column 3: presets; clicking one edits it
        presetRows.clear();
        List<Preset> presets = config.presets;
        Preset defaultPreset = config.defaultPreset();
        pageCount = (presets.size() + PRESETS_PER_PAGE - 1) / PRESETS_PER_PAGE;
        page = Math.max(0, Math.min(page, pageCount - 1));
        int from = page * PRESETS_PER_PAGE;
        int y = TOP;
        for (Preset preset : presets.subList(from, Math.min(presets.size(), from + PRESETS_PER_PAGE))) {
            Button row = addRenderableWidget(Button.builder(
                            Component.literal(preset.displayName() + (preset == defaultPreset ? " ✔" : "")),
                            button -> minecraft.gui.setScreen(new PresetScreen(this, preset)))
                    .bounds(col3 + 22, y, columnWidth - 22, 20)
                    .tooltip(Tooltip.create(Component.literal(preset == defaultPreset
                            ? "Click to edit. This is the default preset, used when no other fits the gamemode."
                            : "Click to edit")))
                    .build());
            presetRows.add(new PresetRow(preset, row));
            y += ROW;
        }
        int bottomRow = TOP + PRESETS_PER_PAGE * ROW;
        boolean paged = pageCount > 1;
        addRenderableWidget(Button.builder(Component.literal("+ New preset"), button -> {
                    Preset preset = new Preset();
                    presets.add(preset);
                    page = (presets.size() - 1) / PRESETS_PER_PAGE;
                    minecraft.gui.setScreen(new PresetScreen(this, preset));
                })
                .bounds(col3 + (paged ? 22 : 0), bottomRow, columnWidth - (paged ? 44 : 0), 20)
                .build());
        if (paged) {
            Button previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> turnPage(-1))
                    .bounds(col3, bottomRow, 20, 20)
                    .build());
            previous.active = page > 0;
            Button next = addRenderableWidget(Button.builder(Component.literal(">"), button -> turnPage(1))
                    .bounds(col3 + columnWidth - 20, bottomRow, 20, 20)
                    .build());
            next.active = page < pageCount - 1;
        }

        addRenderableWidget(Button.builder(Component.literal("Done"), button -> onClose())
                .bounds(width / 2 - 100, height - 28, 200, 20)
                .build());
    }

    private void turnPage(int by) {
        page += by;
        rebuildWidgets();
    }

    static CycleButton<Boolean> toggle(int x, int y, int width, String label, boolean value, Consumer<Boolean> setter) {
        return CycleButton.onOffBuilder(value)
                .create(x, y, width, 20, Component.literal(label), (button, newValue) -> setter.accept(newValue));
    }

    /** A preset's item, or its first letter while items aren't loaded (title screen before joining a world). */
    static void drawIcon(GuiGraphicsExtractor g, Font font, Preset preset, int x, int y) {
        ItemStack stack = preset.iconStack();
        if (stack.isEmpty()) {
            g.centeredText(font, preset.displayName().substring(0, 1), x + 8, y + 4, WHITE);
        } else {
            g.item(stack, x, y);
        }
    }
    private Button keyRow(int x, int y, KeyMapping mapping) {
        Button button = addRenderableWidget(Button.builder(Component.empty(), b -> {
                    listeningFor = mapping;
                    updateKeyLabels();
                })
                .bounds(x, y, columnWidth - 42, 20)
                .build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), b -> setKey(mapping, mapping.getDefaultKey()))
                .bounds(x + columnWidth - 40, y, 40, 20)
                .build());
        button.setMessage(keyLabel(mapping));
        return button;
    }

    private Component keyLabel(KeyMapping mapping) {
        String name = mapping == MatchStatsClient.menuKey ? "Menu key: "
                : mapping == MatchStatsClient.toggleKey ? "On/Off key: " : "History key: ";
        Component key = mapping.getTranslatedKeyMessage();
        if (listeningFor == mapping) {
            return Component.literal(name)
                    .append(Component.literal("> ").withStyle(ChatFormatting.YELLOW))
                    .append(key.copy().withStyle(ChatFormatting.YELLOW))
                    .append(Component.literal(" <").withStyle(ChatFormatting.YELLOW));
        }
        return Component.literal(name).append(key);
    }

    private void updateKeyLabels() {
        menuKeyButton.setMessage(keyLabel(MatchStatsClient.menuKey));
        historyKeyButton.setMessage(keyLabel(MatchStatsClient.historyKey));
        toggleKeyButton.setMessage(keyLabel(MatchStatsClient.toggleKey));
    }

    private void setKey(KeyMapping mapping, InputConstants.Key key) {
        listeningFor = null;
        mapping.setKey(key);
        KeyMapping.resetMapping();
        minecraft.options.save();
        updateKeyLabels();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listeningFor != null) {
            // Esc unbinds, like the vanilla Controls screen
            setKey(listeningFor, event.key() == InputConstants.KEY_ESCAPE ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            return true;
        }
        if (MatchStatsClient.menuKey.matches(event)) {
            onClose(); // the menu key also closes the menu
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(font, title, width / 2, 14, WHITE);
        g.text(font, "General", col1, TOP - 11, GOLD);
        g.text(font, "Matches", col2, TOP - 11, GOLD);
        g.text(font, pageCount > 1 ? "Presets " + (page + 1) + "/" + pageCount : "Presets", col3, TOP - 11, GOLD);
        for (PresetRow row : presetRows) {
            drawIcon(g, font, row.preset(), col3 + 2, row.button().getY() + 2);
        }
        if (listeningFor != null) {
            g.text(font, "Press a key (Esc unbinds)", col1, TOP + 6 * ROW + 4, WHITE);
        }
    }
    @Override
    public void onClose() {
        MatchStatsConfig.save();
        minecraft.gui.setScreen(parent);
    }

    private static class HistorySizeSlider extends AbstractSliderButton {
        private final MatchStatsConfig config;

        HistorySizeSlider(int x, int y, int width, MatchStatsConfig config) {
            super(x, y, width, 20, Component.empty(), toValue(config.clampedHistorySize()));
            this.config = config;
            updateMessage();
        }

        private static double toValue(int size) {
            return (size - MatchStatsConfig.MIN_HISTORY) / (double) (MatchStatsConfig.MAX_HISTORY - MatchStatsConfig.MIN_HISTORY);
        }

        private int size() {
            return MatchStatsConfig.MIN_HISTORY
                    + (int) Math.round(value * (MatchStatsConfig.MAX_HISTORY - MatchStatsConfig.MIN_HISTORY));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal("Matches saved: " + size()));
        }

        @Override
        protected void applyValue() {
            config.historySize = size();
        }
    }
}
