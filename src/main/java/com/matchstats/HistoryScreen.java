package com.matchstats;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;

/** List of the last 10 matches; clicking one opens its full stats. */
public class HistoryScreen extends Screen {
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("MMM d, h:mm a");
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GRAY = 0xFFAAAAAA;

    private static final int ROWS_PER_PAGE = 10;

    private record IconRow(String server, int x, int y, int size) {}

    private List<MatchStats> matches;
    private final List<IconRow> iconRows = new ArrayList<>();
    /** Kept across reopening from a match's stats so Back returns to the same page. */
    private int page;

    public HistoryScreen() {
        super(Component.literal("Match History"));
    }

    static String formatDateTime(long millis) {
        return DATE_TIME.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()));
    }

    static ChatFormatting resultColor(String result) {
        return switch (result) {
            case "Win" -> ChatFormatting.GREEN;
            case "Loss" -> ChatFormatting.RED;
            default -> ChatFormatting.GRAY;
        };
    }

    @Override
    protected void init() {
        matches = MatchHistory.get();
        iconRows.clear();

        // 10 rows per page, shrunk on small windows to fit between the title and the bottom buttons
        int rowHeight = Math.max(14, Math.min(22, (height - 70) / ROWS_PER_PAGE));
        int pageCount = Math.max(1, (matches.size() + ROWS_PER_PAGE - 1) / ROWS_PER_PAGE);
        page = Math.min(page, pageCount - 1);
        int y = 32;
        int from = page * ROWS_PER_PAGE;
        for (MatchStats match : matches.subList(from, Math.min(matches.size(), from + ROWS_PER_PAGE))) {
            var label = Component.literal(match.result()).withStyle(resultColor(match.result()))
                    .append(Component.literal(" vs " + match.opponentName()).withStyle(ChatFormatting.WHITE));
            if (match.gamemode() != null) {
                label.append(Component.literal(" · " + match.gamemode()).withStyle(ChatFormatting.AQUA));
            }
            label.append(Component.literal("  " + formatDateTime(match.endedAtMillis())).withStyle(ChatFormatting.GRAY));
            // Server icon first, then the button, centered together
            int iconSize = rowHeight - 2;
            int rowWidth = Math.min(360, width - iconSize - 24);
            int rowLeft = width / 2 - (iconSize + 4 + rowWidth) / 2;
            iconRows.add(new IconRow(match.server(), rowLeft, y, iconSize));
            addRenderableWidget(Button.builder(label, button -> minecraft.gui.setScreen(new StatsScreen(match, this, false)))
                    .bounds(rowLeft + iconSize + 4, y, rowWidth, iconSize)
                    .build());
            y += rowHeight;
        }

        addRenderableWidget(Button.builder(Component.literal("Close"), button -> onClose())
                .bounds(width / 2 - 50, height - 28, 100, 20)
                .build());

        if (pageCount > 1) {
            Button previous = addRenderableWidget(Button.builder(Component.literal("<"), button -> {
                        page--;
                        rebuildWidgets();
                    })
                    .bounds(width / 2 - 80, height - 28, 24, 20)
                    .build());
            previous.active = page > 0;
            Button next = addRenderableWidget(Button.builder(Component.literal(">"), button -> {
                        page++;
                        rebuildWidgets();
                    })
                    .bounds(width / 2 + 56, height - 28, 24, 20)
                    .build());
            next.active = page < pageCount - 1;
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        g.centeredText(font, title, width / 2, 14, WHITE);
        for (IconRow row : iconRows) {
            g.blit(RenderPipelines.GUI_TEXTURED, ServerIcons.texture(row.server()), row.x(), row.y(),
                    0f, 0f, row.size(), row.size(), row.size(), row.size());
            if (mouseX >= row.x() && mouseX < row.x() + row.size() && mouseY >= row.y() && mouseY < row.y() + row.size()) {
                String server = row.server() == null || row.server().isEmpty() ? "Singleplayer" : row.server();
                g.setTooltipForNextFrame(font, Component.literal(server), mouseX, mouseY);
            }
        }
        if (matches.isEmpty()) {
            g.centeredText(font, "No matches yet. Finish a fight and it will show up here.", width / 2, height / 2 - 4, GRAY);
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
