package com.matchstats;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;

public class MatchStatsClient implements ClientModInitializer {
    /** Opens the settings menu. Default is the key right of 0: sharp s on German keyboards, - on US ones. */
    public static KeyMapping menuKey;
    /** Opens the match history. Default Y; change it in Mod Menu or Options > Controls. */
    public static KeyMapping historyKey;
    /** Turns tracking fully on/off. Default U. */
    public static KeyMapping toggleKey;

    public static void toggleEnabled(Minecraft client) {
        MatchStatsConfig config = MatchStatsConfig.get();
        config.enabled = !config.enabled;
        MatchStatsConfig.save();
        if (!config.enabled) MatchTracker.cancel();
        if (client.player != null) {
            client.player.sendOverlayMessage(Component.literal("Match Stats: ")
                    .append(config.enabled
                            ? Component.literal("ON").withStyle(ChatFormatting.GREEN)
                            : Component.literal("OFF").withStyle(ChatFormatting.RED)));
        }
    }

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("matchstats", "main"));
        menuKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.matchstats.menu", InputConstants.KEY_MINUS, category));
        historyKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.matchstats.history", InputConstants.KEY_Y, category));
        toggleKey = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.matchstats.toggle", InputConstants.KEY_U, category));

        // You hit an entity -> may start a match / marks a hit attempt on the opponent
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (level.isClientSide()) {
                MatchTracker.onAttack(player, entity);
            }
            return InteractionResult.PASS;
        });

        // Every client tick: update stats, check if the match ended, open screens
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            MatchTracker.tick(client);
            while (menuKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new ConfigScreen(null));
                }
            }
            while (historyKey.consumeClick()) {
                if (client.gui.screen() == null) {
                    client.gui.setScreen(new HistoryScreen());
                }
            }
            while (toggleKey.consumeClick()) {
                toggleEnabled(client);
            }
        });

        // Server kill messages (duel servers often skip the real death)
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) MatchTracker.onGameMessage(message);
        });

        // Thrown potions and ender pearls (yours and your opponent's)
        ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> MatchTracker.onEntityLoad(entity));
        ClientEntityEvents.ENTITY_UNLOAD.register((entity, level) -> MatchTracker.onEntityUnload(entity));

        // Leaving a server clears everything
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> MatchTracker.reset());
    }
}
