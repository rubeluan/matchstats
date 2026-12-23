package com.matchstats;

import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ServerData;

/**
 * A clickable "view inventory" command a server (PvPHQ, PvP Club, Minemen, ...) put in chat around a match.
 * label is the clickable text, command is what clicking it runs (with or without the leading slash).
 */
public record ServerLink(String label, String command) {

    /** Inventory links only: never run any other command a server puts in chat. */
    static boolean looksLikeInventoryLink(String command, String label) {
        String c = command.toLowerCase(Locale.ROOT);
        String l = label.toLowerCase(Locale.ROOT);
        if (c.contains("invite") || l.contains("invite")) return false;
        return c.contains("inv") || l.contains("inv");
    }

    /**
     * The network the player is on, e.g. "pvphq.com" for both Pvphq.com and play.lim-de.pvphq.com,
     * so a link still works after the server moves you between its own hosts. Empty in singleplayer.
     */
    static String currentNetwork() {
        ServerData server = Minecraft.getInstance().getCurrentServer();
        return server == null ? "" : networkOf(server.ip);
    }

    /** "play.lim-de.pvphq.com:25565" -> "pvphq.com"; IP addresses are kept whole. */
    static String networkOf(String address) {
        if (address == null) return "";
        String host = address.toLowerCase(Locale.ROOT).trim();
        int port = host.lastIndexOf(':');
        if (port > 0 && host.indexOf(':') == port) host = host.substring(0, port);
        if (host.endsWith(".")) host = host.substring(0, host.length() - 1);
        String[] parts = host.split("\\.");
        if (parts.length <= 2 || host.chars().allMatch(ch -> ch == '.' || Character.isDigit(ch))) return host;
        return parts[parts.length - 2] + "." + parts[parts.length - 1];
    }
}
