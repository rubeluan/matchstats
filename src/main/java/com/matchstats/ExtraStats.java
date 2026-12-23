package com.matchstats;

/**
 * More numbers for one player's side of a match, added after PlayerStats. Matches saved before that have none (null).
 * Health is in half hearts. -1 means "not known" (e.g. how many pots your opponent had left).
 */
public record ExtraStats(
        /** 1 = landed the first hit, 0 = the other player did, -1 = nobody hit. */
        int firstHit,
        int combos,
        int sprintHits,
        float biggestHit,
        /** Damage from hits only, without crystals, fire or falling. */
        float hitDamage,
        float lowestHealth,
        int hitsBlocked,
        /** Estimated from the attacker's weapon: the server doesn't send blocked damage. */
        float damageBlocked,
        int smashHits,
        float highestFall,
        float biggestSmash,
        int windCharges,
        int potsLeft,
        int healPots,
        int healPotsHit,
        float potHealed,
        int crystalsPlaced,
        int crystalsBroken,
        int anchorsPlaced,
        float retotemSeconds
) {
}