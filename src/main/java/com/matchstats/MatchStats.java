package com.matchstats;

import java.util.List;
import java.util.Map;

import com.google.gson.JsonElement;

/**
 * One finished match, shown on the stats screen and saved in the match history.
 * The gear maps go from an EquipmentSlot name to the item last seen in it, encoded with ItemStack.CODEC.
 * server is the network the match was played on (see ServerLink.currentNetwork).
 */
public record MatchStats(
        String result,
        String opponentName,
        float durationSeconds,
        long endedAtMillis,
        PlayerStats you,
        PlayerStats opponent,
        Map<String, JsonElement> yourGear,
        Map<String, JsonElement> opponentGear,
        String server,
        /** Filled in as the server's post-match messages arrive, so it is a mutable list. */
        List<ServerLink> serverLinks,
        /** For drawing the players' heads; null in matches saved by older versions. */
        String yourUuid,
        String opponentUuid,
        /** e.g. "Unranked Spear Mace", read from the server's queue/kit messages; null if it never said. */
        String gamemode,
        /** Null in matches saved by older versions. */
        MatchRecord record
) {
}
