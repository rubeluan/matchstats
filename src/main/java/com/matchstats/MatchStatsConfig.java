package com.matchstats;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import net.fabricmc.loader.api.FabricLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** User settings, saved to config/matchstats/settings.json and edited in ConfigScreen. */
public final class MatchStatsConfig {
    public static final int MIN_HISTORY = 1;
    public static final int MAX_HISTORY = 50;

    private static final Logger LOGGER = LoggerFactory.getLogger("matchstats");
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("matchstats").resolve("settings.json");

    private static MatchStatsConfig instance;

    // Behavior
    /** Off: nothing is tracked (toggled with the toggle key). */
    public boolean enabled = true;
    /** Don't save fights against bots (NPCs that aren't in the tab list). */
    public boolean ignoreBots = true;
    /** Don't save fights where another player joined in (2v2s, team fights). */
    public boolean ignoreTeamFights = true;
    public boolean showAfterMatch = true;
    public int historySize = 10;
    public boolean detectKillMessages = true;
    public boolean endOnWorldChange = true;

    // What the stats screen shows, per gamemode. Never empty once loaded.
    public List<Preset> presets = new ArrayList<>();
    /** The preset for matches no other preset fits. */
    public String defaultPresetId;

    // Settings from before presets existed; moved into the first preset and then no longer saved
    private Boolean showGear;
    private Set<String> hiddenStats;

    public static MatchStatsConfig get() {
        if (instance == null) load();
        return instance;
    }

    public Preset defaultPreset() {
        for (Preset preset : presets) {
            if (preset.id.equals(defaultPresetId)) return preset;
        }
        return presets.get(0);
    }

    /** The preset that fits a match's gamemode best (null = unknown gamemode), else the default one. */
    public Preset presetFor(String gamemode) {
        Preset best = null;
        int bestLength = 0;
        if (gamemode != null) {
            for (Preset preset : presets) {
                int length = preset.matchLength(gamemode);
                if (length > bestLength) {
                    best = preset;
                    bestLength = length;
                }
            }
        }
        return best == null ? defaultPreset() : best;
    }

    /** Makes sure there is at least one usable preset, taking over the settings from before presets existed. */
    private void preparePresets() {
        if (presets == null) presets = new ArrayList<>();
        presets.removeIf(Objects::isNull);
        presets.forEach(Preset::repair);
        if (presets.isEmpty()) {
            Preset preset = new Preset();
            preset.name = "Default";
            if (showGear != null) preset.showGear = showGear;
            if (hiddenStats != null) preset.hiddenStats.addAll(hiddenStats);
            presets.add(preset);
            defaultPresetId = preset.id;
        }
        showGear = null;
        hiddenStats = null;
    }

    public int clampedHistorySize() {
        return Math.max(MIN_HISTORY, Math.min(MAX_HISTORY, historySize));
    }

    private static void load() {
        instance = new MatchStatsConfig();
        if (Files.exists(FILE)) read();
        instance.preparePresets();
    }

    private static void read() {
        try (Reader reader = Files.newBufferedReader(FILE, StandardCharsets.UTF_8)) {
            MatchStatsConfig saved = GSON.fromJson(reader, MatchStatsConfig.class);
            if (saved != null) instance = saved;
        } catch (IOException | JsonParseException e) {
            LOGGER.warn("Could not read settings from {}", FILE, e);
        }
    }

    public static void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Path temp = FILE.resolveSibling("settings.json.tmp");
            try (Writer writer = Files.newBufferedWriter(temp, StandardCharsets.UTF_8)) {
                GSON.toJson(get(), writer);
            }
            Files.move(temp, FILE, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOGGER.warn("Could not save settings to {}", FILE, e);
        }
    }
}
