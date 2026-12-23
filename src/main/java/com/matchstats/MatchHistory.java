package com.matchstats;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The most recent matches, newest first, saved to config/matchstats/history.json. */
public final class MatchHistory {
    private static final Logger LOGGER = LoggerFactory.getLogger("matchstats");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("matchstats").resolve("history.json");

    private static List<MatchStats> matches;

    private MatchHistory() {}

    public static List<MatchStats> get() {
        if (matches == null) load();
        return Collections.unmodifiableList(matches);
    }

    public static void add(MatchStats stats) {
        if (matches == null) load();
        matches.add(0, stats);
        int max = MatchStatsConfig.get().clampedHistorySize();
        while (matches.size() > max) {
            matches.remove(matches.size() - 1);
        }
        save();
    }

    private static void load() {
        matches = new ArrayList<>();
        if (!Files.exists(FILE)) return;
        try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonArray()) return;
            for (JsonElement element : root.getAsJsonArray()) {
                if (!element.isJsonObject() || matches.size() >= MatchStatsConfig.MAX_HISTORY) continue;
                JsonObject json = element.getAsJsonObject();
                try {
                    matches.add(json.has("you") ? GSON.fromJson(json, MatchStats.class) : fromLegacy(json));
                } catch (RuntimeException e) {
                    LOGGER.warn("Skipping a match history entry that could not be read", e);
                }
            }
        } catch (IOException | JsonParseException e) {
            LOGGER.warn("Could not read match history from {}", FILE, e);
        }
    }

    /** Matches saved before both sides were tracked: one set of numbers for you, some mirrored for the opponent. */
    private static MatchStats fromLegacy(JsonObject json) {
        PlayerStats you = PlayerStats.legacy(
                getInt(json, "clicks"), getInt(json, "hitsLanded"), getInt(json, "longestCombo"),
                getFloat(json, "damageDealt"), getInt(json, "potsUsed"), getInt(json, "gapplesEaten"),
                getInt(json, "totemsPopped"));
        PlayerStats opponent = PlayerStats.legacy(
                -1, getInt(json, "hitsTaken"), -1, getFloat(json, "damageTaken"), -1, -1,
                getInt(json, "opponentTotemsPopped"));

        Map<String, JsonElement> opponentGear = new LinkedHashMap<>();
        if (json.has("opponentGear") && json.get("opponentGear").isJsonObject()) {
            json.getAsJsonObject("opponentGear").entrySet().forEach(e -> opponentGear.put(e.getKey(), e.getValue()));
        }
        List<ServerLink> links = new ArrayList<>();
        if (json.has("serverLinks") && json.get("serverLinks").isJsonArray()) {
            for (JsonElement link : json.getAsJsonArray("serverLinks")) {
                links.add(GSON.fromJson(link, ServerLink.class));
            }
        }
        return new MatchStats(
                getString(json, "result", "Ended"), getString(json, "opponentName", "?"),
                getFloat(json, "durationSeconds"),
                json.has("endedAtMillis") ? json.get("endedAtMillis").getAsLong() : 0L,
                you, opponent, Map.of(), opponentGear, getString(json, "server", ""), links, null, null, null, null);
    }

    private static int getInt(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsInt() : -1;
    }

    private static float getFloat(JsonObject json, String key) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsFloat() : -1f;
    }

    private static String getString(JsonObject json, String key, String fallback) {
        return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback;
    }

    public static void save() {
        if (matches == null) return;
        try {
            Files.createDirectories(FILE.getParent());
            Path temp = FILE.resolveSibling("history.json.tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(matches, writer);
            }
            Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOGGER.warn("Could not save match history to {}", FILE, e);
        }
    }
}
