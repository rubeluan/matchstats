package com.matchstats;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Wins and losses over all matches, saved to config/matchstats/records.json. Kept apart from the match history,
 * which only holds the last few matches. "Ended" matches count for nothing.
 */
public final class MatchRecords {
    private static final Logger LOGGER = LoggerFactory.getLogger("matchstats");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("matchstats").resolve("records.json");

    private static final class Tally {
        int wins, losses;

        void add(String result) {
            if (result.equals("Win")) wins++;
            else if (result.equals("Loss")) losses++;
        }
    }

    private static final class Data {
        Tally total = new Tally();
        int streak;
        /** By opponent UUID, and by gamemode in lower case. */
        Map<String, Tally> opponents = new HashMap<>();
        Map<String, Tally> gamemodes = new HashMap<>();
    }

    private static Data data;

    private MatchRecords() {}

    /** Counts a match that just ended (call before adding it to the history) and returns the new totals. */
    public static MatchRecord add(String result, String opponentUuid, String gamemode) {
        if (data == null) load();
        count(result, opponentUuid, gamemode);
        save();
        Tally opponent = data.opponents.getOrDefault(opponentUuid, new Tally());
        Tally mode = gamemode == null ? null : data.gamemodes.getOrDefault(key(gamemode), new Tally());
        return new MatchRecord(data.total.wins, data.total.losses, data.streak, opponent.wins, opponent.losses,
                mode == null ? -1 : mode.wins, mode == null ? -1 : mode.losses);
    }

    private static void count(String result, String opponentUuid, String gamemode) {
        if (!result.equals("Win") && !result.equals("Loss")) return;
        data.total.add(result);
        data.streak = result.equals("Win") ? data.streak + 1 : 0;
        if (opponentUuid != null) data.opponents.computeIfAbsent(opponentUuid, k -> new Tally()).add(result);
        if (gamemode != null) data.gamemodes.computeIfAbsent(key(gamemode), k -> new Tally()).add(result);
    }

    private static String key(String gamemode) {
        return gamemode.toLowerCase(Locale.ROOT);
    }

    private static void load() {
        data = new Data();
        if (!Files.exists(FILE)) {
            // First time: start from the matches still in the history, oldest first
            List<MatchStats> history = MatchHistory.get();
            for (int i = history.size() - 1; i >= 0; i--) {
                MatchStats match = history.get(i);
                if (match.result() != null) count(match.result(), match.opponentUuid(), match.gamemode());
            }
            return;
        }
        try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            Data saved = GSON.fromJson(reader, Data.class);
            if (saved != null && saved.total != null && saved.opponents != null && saved.gamemodes != null) data = saved;
        } catch (IOException | JsonParseException e) {
            LOGGER.warn("Could not read win/loss records from {}", FILE, e);
        }
    }

    private static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Path temp = FILE.resolveSibling("records.json.tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(data, writer);
            }
            Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOGGER.warn("Could not save win/loss records to {}", FILE, e);
        }
    }
}