package com.matchstats;

/**
 * One player's side of a match. The same numbers are kept for you and for your opponent,
 * worked out from what the server shows your client. -1 means "not recorded" (matches saved by older versions).
 */
public record PlayerStats(
        int clicks,
        int hitsLanded,
        int longestCombo,
        int critHits,
        int sweepHits,
        int knockbackHits,
        int reachHits,
        int lungeSwapAttempts,
        int lungeSwapHits,
        int pearlCatches,
        float damageDealt,
        float damageHealed,
        int shieldBreaks,
        int shieldStuns,
        int stunWebs,
        int blocksPlaced,
        int watersPlaced,
        int cobwebsPlaced,
        int potsUsed,
        int gapplesEaten,
        int totemsPopped,
        /** Null in matches saved before these existed. */
        ExtraStats extra
) {
    /** A side from a match saved before these stats existed: only the given numbers are known. */
    static PlayerStats legacy(int clicks, int hitsLanded, int longestCombo, float damageDealt,
                              int potsUsed, int gapplesEaten, int totemsPopped) {
        return new PlayerStats(clicks, hitsLanded, longestCombo, -1, -1, -1, -1, -1, -1, -1,
                damageDealt, -1, -1, -1, -1, -1, -1, -1, potsUsed, gapplesEaten, totemsPopped, null);
    }
}
