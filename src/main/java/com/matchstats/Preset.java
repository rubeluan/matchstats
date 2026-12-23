package com.matchstats;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** What the stats screen shows for one gamemode, with a name and an item as its icon. Saved in settings.json. */
public final class Preset {
    static final String DEFAULT_ICON = "minecraft:diamond_sword";

    public String id = UUID.randomUUID().toString();
    public String name = "New Preset";
    /** Item id, e.g. "minecraft:mace". */
    public String icon = DEFAULT_ICON;
    /** Gamemodes this preset is for, separated by commas. Empty: the preset's name is the gamemode. */
    public String gamemodes = "";
    public boolean showGear = true;
    /** Everything is shown except the stats listed here (Stat names). */
    public Set<String> hiddenStats = new HashSet<>();

    /** Fills in anything missing after loading a hand-edited or damaged file. */
    void repair() {
        if (id == null || id.isEmpty()) id = UUID.randomUUID().toString();
        if (name == null) name = "";
        if (icon == null) icon = DEFAULT_ICON;
        if (gamemodes == null) gamemodes = "";
        if (hiddenStats == null) hiddenStats = new HashSet<>();
    }

    public String displayName() {
        return name.isBlank() ? "Unnamed" : name.trim();
    }

    public boolean isShown(Stat stat) {
        return !hiddenStats.contains(stat.name());
    }

    public void setShown(Stat stat, boolean shown) {
        if (shown) {
            hiddenStats.remove(stat.name());
        } else {
            hiddenStats.add(stat.name());
        }
    }

    /** The icon to draw; empty when the item doesn't exist or items aren't loaded yet. */
    public ItemStack iconStack() {
        Identifier itemId = Identifier.tryParse(icon);
        return itemId == null ? ItemStack.EMPTY : stackOf(BuiltInRegistries.ITEM.getValue(itemId));
    }

    /** Minecraft only loads item data when you join a world; before that a stack can't be made (title screen). */
    static ItemStack stackOf(Item item) {
        return item.builtInRegistryHolder().areComponentsBound() ? new ItemStack(item) : ItemStack.EMPTY;
    }

    /**
     * How well this preset fits a gamemode: the length of the longest of its gamemodes found in it as whole words,
     * so "Spear Mace" beats "Mace" for "Unranked Spear Mace". 0 = doesn't fit.
     */
    int matchLength(String gamemode) {
        String target = " " + normalize(gamemode) + " ";
        int best = 0;
        for (String part : (gamemodes.isBlank() ? name : gamemodes).split(",")) {
            String wanted = normalize(part);
            if (!wanted.isEmpty() && target.contains(" " + wanted + " ")) best = Math.max(best, wanted.length());
        }
        return best;
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
