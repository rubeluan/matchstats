package com.matchstats;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ResolvableProfile;

/**
 * Stats of one match, yours next to your opponent's. Shown right after a match (fromMatchEnd)
 * or opened from the history (parent set). Scroll for more; Esc or Close/Back closes it.
 */
public class StatsScreen extends Screen {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;
    private static final int GOLD = 0xFFFFAA00;
    private static final int GREEN = 0xFF55FF55;
    private static final int RED = 0xFFFF5555;
    private static final int AQUA = 0xFF55FFFF;
    private static final int SLOT_BACKGROUND = 0x80000000;
    private static final int SCROLLBAR = 0x80FFFFFF;

    private static final int ROW_HEIGHT = 10;
    private static final int SECTION_HEIGHT = 13;
    private static final int TABLE_HALF_WIDTH = 110;

    /** Armor top to bottom, then hands. */
    static final EquipmentSlot[] GEAR_SLOTS = {
            EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET,
            EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND
    };

    private final MatchStats stats;
    private final Screen parent;
    private final boolean fromMatchEnd;
    private final List<ItemStack> yourGear = new ArrayList<>();
    private final List<ItemStack> opponentGear = new ArrayList<>();
    private int shownLinkCount;

    /** Whose stats and gear are shown: false = yours, true = the opponent's. */
    private boolean showOpponent;
    private ResolvableProfile yourProfile;
    private ResolvableProfile opponentProfile;
    private Button youButton;
    private Button opponentButton;

    /** Picked from the match's gamemode; the corner button switches to another one for this view. */
    private Preset preset;
    private Button presetButton;

    private double scroll;
    private int tableTop;
    private int tableBottom;

    public StatsScreen(MatchStats stats, Screen parent, boolean fromMatchEnd) {
        super(Component.literal("Match Stats"));
        this.stats = stats;
        this.parent = parent;
        this.fromMatchEnd = fromMatchEnd;
    }

    @Override
    protected void init() {
        decodeGear(stats.yourGear(), yourGear);
        decodeGear(stats.opponentGear(), opponentGear);
        if (yourProfile == null) {
            yourProfile = profile(stats.yourUuid(), minecraft.getGameProfile().id(), null);
            opponentProfile = profile(stats.opponentUuid(), null, stats.opponentName());
        }

        List<Preset> presets = MatchStatsConfig.get().presets;
        if (preset == null || !presets.contains(preset)) preset = MatchStatsConfig.get().presetFor(stats.gamemode());
        presetButton = null;
        if (presets.size() > 1) {
            presetButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
                        preset = presets.get((presets.indexOf(preset) + 1) % presets.size());
                        scroll = 0;
                        rebuildWidgets();
                    })
                    .bounds(width - 26, 6, 20, 20)
                    .tooltip(Tooltip.create(Component.literal("Preset: " + preset.displayName() + "\nClick for the next one")))
                    .build());
        }

        boolean hasLinks = addServerLinkButtons();

        // The two heads below the stats: pick whose stats and gear are shown
        int headsY = height - (hasLinks ? 52 : 28) - 26;
        int headWidth = 110;
        int headsLeft = width / 2 - headWidth - 3;
        youButton = addRenderableWidget(Button.builder(Component.literal("You"), button -> select(false))
                .bounds(headsLeft, headsY, headWidth, 20)
                .build());
        opponentButton = addRenderableWidget(Button.builder(Component.literal(stats.opponentName()), button -> select(true))
                .bounds(headsLeft + headWidth + 6, headsY, headWidth, 20)
                .build());

        if (parent != null) {
            addRenderableWidget(Button.builder(Component.literal("Back"), button -> onClose())
                    .bounds(width / 2 - 50, height - 28, 100, 20)
                    .build());
        } else {
            addRenderableWidget(Button.builder(Component.literal("Match History"), button -> {
                        if (fromMatchEnd) MatchTracker.onStatsClosed();
                        minecraft.gui.setScreen(new HistoryScreen());
                    })
                    .bounds(width / 2 - 104, height - 28, 100, 20)
                    .build());
            addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                    .bounds(width / 2 + 4, height - 28, 100, 20)
                    .build());
        }

        tableTop = preset.showGear ? 80 : 48;
        tableBottom = headsY - 4;
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
    }

    private void select(boolean opponent) {
        showOpponent = opponent;
        scroll = 0;
    }

    /** A head to draw: from the saved UUID, else the fallback UUID, else the name (looked up in the background). */
    private static ResolvableProfile profile(String uuid, UUID fallbackUuid, String name) {
        if (uuid != null) {
            try {
                return ResolvableProfile.createUnresolved(UUID.fromString(uuid));
            } catch (IllegalArgumentException ignored) {
                // fall through
            }
        }
        if (fallbackUuid != null) return ResolvableProfile.createUnresolved(fallbackUuid);
        return ResolvableProfile.createUnresolved(name == null ? "" : name);
    }

    private void decodeGear(Map<String, JsonElement> saved, List<ItemStack> into) {
        into.clear();
        for (EquipmentSlot slot : GEAR_SLOTS) {
            into.add(saved == null ? ItemStack.EMPTY : decode(saved.get(slot.name())));
        }
    }

    /**
     * "Open inventory" buttons for the server's own inventory view (PvPHQ, PvP Club, Minemen...).
     * Links naming the opponent come first; at most two are shown.
     */
    private boolean addServerLinkButtons() {
        List<ServerLink> links = stats.serverLinks() == null ? List.of() : new ArrayList<>(stats.serverLinks());
        shownLinkCount = links.size();
        if (links.isEmpty()) return false;

        String opponent = stats.opponentName().toLowerCase(Locale.ROOT);
        links.sort(Comparator.comparing(link -> !(link.label() + " " + link.command()).toLowerCase(Locale.ROOT).contains(opponent)));
        links = links.subList(0, Math.min(2, links.size()));

        boolean sameServer = stats.server() != null && !stats.server().isEmpty()
                && stats.server().equals(ServerLink.currentNetwork()) && minecraft.getConnection() != null;
        int buttonWidth = links.size() == 1 ? 208 : 152;
        int x = width / 2 - (links.size() * buttonWidth + (links.size() - 1) * 4) / 2;
        for (ServerLink link : links) {
            String label = link.label().length() > 22 ? link.label().substring(0, 21) + "…" : link.label();
            Button button = addRenderableWidget(Button.builder(Component.literal("Open inventory: " + label), b -> openServerLink(link))
                    .bounds(x, height - 52, buttonWidth, 20)
                    .tooltip(Tooltip.create(Component.literal(sameServer
                            ? "Runs " + displayCommand(link.command()) + " on the server"
                            : "Only works on " + stats.server() + " (you need to be on that server)")))
                    .build());
            button.active = sameServer;
            x += buttonWidth + 4;
        }
        return true;
    }

    private static String displayCommand(String command) {
        return command.startsWith("/") ? command : "/" + command;
    }

    private void openServerLink(ServerLink link) {
        if (minecraft.getConnection() == null) return;
        String command = link.command().startsWith("/") ? link.command().substring(1) : link.command();
        // Close for good: the server's inventory screen replaces this one, and closing it should return to the game
        if (fromMatchEnd) MatchTracker.onStatsClosed();
        minecraft.gui.setScreen(null);
        minecraft.getConnection().sendCommand(command);
    }

    @Override
    public void tick() {
        super.tick();
        // The server's match report (with its inventory links) can arrive just after this screen opened
        List<ServerLink> links = stats.serverLinks();
        if (links != null && links.size() != shownLinkCount) {
            rebuildWidgets();
        }
    }

    private ItemStack decode(JsonElement json) {
        if (json == null || minecraft.level == null) return ItemStack.EMPTY;
        return ItemStack.CODEC
                .parse(minecraft.level.registryAccess().createSerializationContext(JsonOps.INSTANCE), json)
                .result()
                .orElse(ItemStack.EMPTY);
    }

    // ---- Drawing ----------------------------------------------------------------------------------------

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);

        int center = width / 2;
        int y = 8;
        g.centeredText(font, title, center, y, WHITE);
        y += 12;

        int resultColor = switch (stats.result()) {
            case "Win" -> GREEN;
            case "Loss" -> RED;
            default -> GRAY;
        };
        g.centeredText(font, stats.result() + " vs " + stats.opponentName()
                + "  (" + formatTime(stats.durationSeconds()) + ")", center, y, resultColor);
        y += 11;
        String when = HistoryScreen.formatDateTime(stats.endedAtMillis());
        g.centeredText(font, stats.gamemode() == null ? when : stats.gamemode() + "  ·  " + when, center, y, GRAY);
        y += 15;

        if (preset.showGear) {
            ItemStack hovered = showOpponent
                    ? gearRow(g, stats.opponentName() + "'s gear", RED, opponentGear, center, y, mouseX, mouseY, ItemStack.EMPTY)
                    : gearRow(g, "Your gear", AQUA, yourGear, center, y, mouseX, mouseY, ItemStack.EMPTY);
            if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mouseX, mouseY);
        }

        drawTable(g);
        drawHeads(g);
        if (presetButton != null) ConfigScreen.drawIcon(g, font, preset, presetButton.getX() + 2, presetButton.getY() + 2);
    }

    /** Heads on the two player buttons, with an outline around the one being shown. */
    private void drawHeads(GuiGraphicsExtractor g) {
        Button selected = showOpponent ? opponentButton : youButton;
        int color = showOpponent ? RED : AQUA;
        int x1 = selected.getX() - 1;
        int y1 = selected.getY() - 1;
        int x2 = selected.getX() + selected.getWidth() + 1;
        int y2 = selected.getY() + selected.getHeight() + 1;
        g.fill(x1, y1, x2, y1 + 1, color);
        g.fill(x1, y2 - 1, x2, y2, color);
        g.fill(x1, y1, x1 + 1, y2, color);
        g.fill(x2 - 1, y1, x2, y2, color);

        PlayerFaceExtractor.extractRenderState(g, yourProfile, youButton.getX() + 3, youButton.getY() + 2, 16);
        PlayerFaceExtractor.extractRenderState(g, opponentProfile, opponentButton.getX() + 3, opponentButton.getY() + 2, 16);
    }

    /** One player's armor and held items (last seen during the match); returns the hovered item. */
    private ItemStack gearRow(GuiGraphicsExtractor g, String label, int color, List<ItemStack> gear,
                              int groupCenter, int y, int mouseX, int mouseY, ItemStack hovered) {
        g.centeredText(font, label, groupCenter, y, color);
        y += 11;
        int spacing = 18;
        int handGap = 4;
        int x = groupCenter - (GEAR_SLOTS.length * spacing - 2 + handGap) / 2;
        for (int i = 0; i < gear.size(); i++) {
            if (i == 4) x += handGap;
            ItemStack stack = gear.get(i);
            g.fill(x - 1, y - 1, x + 17, y + 17, SLOT_BACKGROUND);
            if (!stack.isEmpty()) {
                g.item(stack, x, y);
                g.itemDecorations(font, stack, x, y);
                if (mouseX >= x - 1 && mouseX < x + 17 && mouseY >= y - 1 && mouseY < y + 17) hovered = stack;
            }
            x += spacing;
        }
        return hovered;
    }

    /** The selected player's stats, grouped in sections, clipped to the area between the gear and the heads. */
    private void drawTable(GuiGraphicsExtractor g) {
        int center = width / 2;
        int left = center - TABLE_HALF_WIDTH;
        int right = center + TABLE_HALF_WIDTH;
        int valueRight = right - 4;
        PlayerStats side = showOpponent ? stats.opponent() : stats.you();

        g.enableScissor(left, tableTop, right, tableBottom);
        int y = tableTop - (int) scroll;
        boolean anyShown = false;
        for (Stat.Section section : Stat.Section.values()) {
            boolean headerDrawn = false;
            for (Stat stat : Stat.values()) {
                if (stat.section != section || !preset.isShown(stat)) continue;
                if (!headerDrawn) {
                    if (anyShown) y += 3;
                    g.text(font, section.title, left, y + 2, GOLD);
                    y += SECTION_HEIGHT;
                    headerDrawn = true;
                    anyShown = true;
                }
                g.text(font, stat.label, left + 6, y, GRAY);
                String value = stat.valueOf(stats, side);
                g.text(font, value, valueRight - font.width(value), y, WHITE);
                y += ROW_HEIGHT;
            }
        }
        if (!anyShown) {
            g.centeredText(font, "All stats are turned off in this preset.", center, tableTop + 4, GRAY);
        }
        g.disableScissor();

        // Scrollbar when the rows don't fit
        int max = maxScroll();
        if (max > 0) {
            int viewHeight = tableBottom - tableTop;
            int barHeight = Math.max(12, viewHeight * viewHeight / (viewHeight + max));
            int barY = tableTop + (int) ((viewHeight - barHeight) * (scroll / max));
            g.fill(right + 3, barY, right + 5, barY + barHeight, SCROLLBAR);
        }
    }

    private int contentHeight() {
        int height = 0;
        boolean anyShown = false;
        for (Stat.Section section : Stat.Section.values()) {
            int rows = 0;
            for (Stat stat : Stat.values()) {
                if (stat.section == section && preset.isShown(stat)) rows++;
            }
            if (rows == 0) continue;
            if (anyShown) height += 3;
            height += SECTION_HEIGHT + rows * ROW_HEIGHT;
            anyShown = true;
        }
        return height;
    }

    private int maxScroll() {
        return Math.max(0, contentHeight() - (tableBottom - tableTop));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = maxScroll();
        if (max > 0) {
            scroll = Math.max(0, Math.min(max, scroll - scrollY * ROW_HEIGHT * 2));
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    private static String formatTime(float seconds) {
        int total = Math.round(seconds);
        return String.format("%d:%02d", total / 60, total % 60);
    }

    @Override
    public void onClose() {
        if (fromMatchEnd) MatchTracker.onStatsClosed();
        if (parent != null) {
            minecraft.gui.setScreen(parent);
        } else {
            super.onClose();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
