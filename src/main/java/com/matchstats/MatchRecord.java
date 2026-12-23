package com.matchstats;

/** Your wins and losses right after a match: overall, against its opponent and in its gamemode (-1 = gamemode unknown). */
public record MatchRecord(
        int wins, int losses, int streak,
        int opponentWins, int opponentLosses,
        int gamemodeWins, int gamemodeLosses
) {
}