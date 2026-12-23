package com.matchstats;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

import com.mojang.blaze3d.platform.NativeImage;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.FaviconTexture;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.ServerList;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Server icons for the match history, one per network, saved to config/matchstats/server-icons/<network>.png
 * so they still show after the server leaves your server list or you play somewhere else.
 */
public final class ServerIcons {
    public static final Identifier UNKNOWN = Identifier.withDefaultNamespace("textures/misc/unknown_server.png");

    private static final Logger LOGGER = LoggerFactory.getLogger("matchstats");
    private static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("matchstats").resolve("server-icons");

    /** Loaded textures; null value = no icon for that network (don't retry every frame). */
    private static final Map<String, FaviconTexture> textures = new HashMap<>();

    private ServerIcons() {}

    /** Saves the icon of the server you're on now, from the current connection or else your server list. */
    public static void saveCurrent(String network) {
        if (network == null || network.isEmpty()) return;
        byte[] icon = findIcon(network);
        if (icon == null) return;
        try {
            Files.createDirectories(DIR);
            Files.write(file(network), icon);
            FaviconTexture old = textures.remove(network);
            if (old != null) old.close();
        } catch (IOException e) {
            LOGGER.warn("Could not save the server icon for {}", network, e);
        }
    }

    private static byte[] findIcon(String network) {
        Minecraft mc = Minecraft.getInstance();
        ServerData current = mc.getCurrentServer();
        if (current != null && current.getIconBytes() != null) return current.getIconBytes();

        // Servers that move you between hosts (e.g. play.lim-de.pvphq.com) may not carry the icon: use the list entry
        ServerList list = new ServerList(mc);
        list.load();
        for (int i = 0; i < list.size(); i++) {
            ServerData entry = list.get(i);
            if (entry.getIconBytes() != null && network.equals(ServerLink.networkOf(entry.ip))) {
                return entry.getIconBytes();
            }
        }
        return null;
    }

    /** The icon texture for a network, or UNKNOWN if there is none. */
    public static Identifier texture(String network) {
        if (network == null || network.isEmpty()) return UNKNOWN;
        if (!textures.containsKey(network)) {
            textures.put(network, load(network));
        }
        FaviconTexture texture = textures.get(network);
        return texture == null || texture.isClosed() ? UNKNOWN : texture.textureLocation();
    }

    private static FaviconTexture load(String network) {
        Path path = file(network);
        if (!Files.exists(path)) return null;
        try {
            NativeImage image = NativeImage.read(Files.readAllBytes(path));
            FaviconTexture texture = FaviconTexture.forServer(Minecraft.getInstance().getTextureManager(), "matchstats/" + network);
            texture.upload(image);
            return texture;
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not load the server icon for {}", network, e);
            return null;
        }
    }

    private static Path file(String network) {
        return DIR.resolve(network.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_") + ".png");
    }
}
