package com.matchstats;

/**
 * Every stat the stats screen can show, in display order, for you and for your opponent.
 * Each can be turned off per preset (PresetScreen).
 */
public enum Stat {
    HITS_LANDED(Section.HITS, "Hits landed") {
        String value(MatchStats m, PlayerStats p) { return count(p.hitsLanded()); }
    },
    LONGEST_COMBO(Section.HITS, "Longest combo") {
        String value(MatchStats m, PlayerStats p) { return count(p.longestCombo()); }
    },
    CRIT_HITS(Section.HITS, "Crit hits") {
        String value(MatchStats m, PlayerStats p) { return count(p.critHits()); }
    },
    SWEEP_HITS(Section.HITS, "Sweep hits") {
        String value(MatchStats m, PlayerStats p) { return count(p.sweepHits()); }
    },
    KNOCKBACK_HITS(Section.HITS, "Knockback hits") {
        String value(MatchStats m, PlayerStats p) { return count(p.knockbackHits()); }
    },
    REACH_HITS(Section.HITS, "Reach hits") {
        String value(MatchStats m, PlayerStats p) { return count(p.reachHits()); }
    },
    LUNGE_SWAP_ACCURACY(Section.HITS, "Lunge swap accuracy") {
        String value(MatchStats m, PlayerStats p) {
            if (p.lungeSwapAttempts() < 0) return "-";
            if (p.lungeSwapAttempts() == 0) return "0/0";
            return p.lungeSwapHits() + "/" + p.lungeSwapAttempts()
                    + String.format(" (%.0f%%)", p.lungeSwapHits() * 100f / p.lungeSwapAttempts());
        }
    },
    PEARL_CATCHES(Section.HITS, "Pearl catches") {
        String value(MatchStats m, PlayerStats p) { return count(p.pearlCatches()); }
    },

    DAMAGE_DEALT(Section.DAMAGE, "Damage dealt") {
        String value(MatchStats m, PlayerStats p) { return hearts(p.damageDealt()); }
    },
    DAMAGE_HEALED(Section.DAMAGE, "Damage healed") {
        String value(MatchStats m, PlayerStats p) { return hearts(p.damageHealed()); }
    },

    SHIELD_BREAKS(Section.SHIELDS, "Shield breaks") {
        String value(MatchStats m, PlayerStats p) { return count(p.shieldBreaks()); }
    },
    SHIELD_STUNS(Section.SHIELDS, "Shield stuns") {
        String value(MatchStats m, PlayerStats p) { return count(p.shieldStuns()); }
    },
    STUN_WEBS(Section.SHIELDS, "Stun webs") {
        String value(MatchStats m, PlayerStats p) { return count(p.stunWebs()); }
    },

    BLOCKS_PLACED(Section.BLOCKS, "Blocks placed") {
        String value(MatchStats m, PlayerStats p) { return count(p.blocksPlaced()); }
    },
    WATERS_PLACED(Section.BLOCKS, "Waters placed") {
        String value(MatchStats m, PlayerStats p) { return count(p.watersPlaced()); }
    },
    COBWEBS_PLACED(Section.BLOCKS, "Cobwebs placed") {
        String value(MatchStats m, PlayerStats p) { return count(p.cobwebsPlaced()); }
    },

    POTS_USED(Section.CONSUMABLES, "Pots used") {
        String value(MatchStats m, PlayerStats p) { return count(p.potsUsed()); }
    },
    GAPPLES_EATEN(Section.CONSUMABLES, "Gapples eaten") {
        String value(MatchStats m, PlayerStats p) { return count(p.gapplesEaten()); }
    },
    TOTEMS_POPPED(Section.CONSUMABLES, "Totems popped") {
        String value(MatchStats m, PlayerStats p) { return count(p.totemsPopped()); }
    },

    ACCURACY(Section.ACCURACY, "Accuracy") {
        String value(MatchStats m, PlayerStats p) {
            if (p.clicks() < 0 || p.hitsLanded() < 0) return "-";
            if (p.clicks() == 0) return "0%";
            return String.format("%.0f%%", Math.min(100f, p.hitsLanded() * 100f / p.clicks()));
        }
    },
    CLICKS(Section.ACCURACY, "Clicks") {
        String value(MatchStats m, PlayerStats p) { return count(p.clicks()); }
    },
    AVERAGE_CPS(Section.ACCURACY, "Average CPS") {
        String value(MatchStats m, PlayerStats p) {
            if (p.clicks() < 0) return "-";
            return String.format("%.1f", m.durationSeconds() <= 0f ? 0f : p.clicks() / m.durationSeconds());
        }
    },

    FIRST_HIT(Section.HITS, "First hit") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null || p.extra().firstHit() < 0 ? "-" : p.extra().firstHit() == 1 ? "Yes" : "No";
        }
    },
    AVERAGE_COMBO(Section.HITS, "Average combo") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null ? "-" : ratio("%.1f", p.hitsLanded(), p.extra().combos());
        }
    },
    CRIT_PERCENT(Section.HITS, "Crit percentage") {
        String value(MatchStats m, PlayerStats p) { return percent(p.critHits(), p.hitsLanded()); }
    },
    SPRINT_HIT_PERCENT(Section.HITS, "Sprint hits") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null ? "-" : percent(p.extra().sprintHits(), p.hitsLanded());
        }
    },

    BIGGEST_HIT(Section.DAMAGE, "Biggest hit") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : hearts(p.extra().biggestHit()); }
    },
    DAMAGE_PER_HIT(Section.DAMAGE, "Damage per hit") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null ? "-" : ratio("%.1f ❤", p.extra().hitDamage() / 2f, p.hitsLanded());
        }
    },
    LOWEST_HEALTH(Section.DAMAGE, "Lowest health") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : hearts(p.extra().lowestHealth()); }
    },

    HITS_BLOCKED(Section.SHIELDS, "Hits blocked") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : count(p.extra().hitsBlocked()); }
    },
    DAMAGE_BLOCKED(Section.SHIELDS, "Damage blocked (est.)") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : hearts(p.extra().damageBlocked()); }
    },

    SMASH_HITS(Section.MACE, "Smash hits") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : count(p.extra().smashHits()); }
    },
    HIGHEST_FALL(Section.MACE, "Highest smash fall") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null || p.extra().smashHits() == 0 ? "-" : String.format("%.1f blocks", p.extra().highestFall());
        }
    },
    BIGGEST_SMASH(Section.MACE, "Biggest smash") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null || p.extra().smashHits() == 0 ? "-" : hearts(p.extra().biggestSmash());
        }
    },
    WIND_CHARGES(Section.MACE, "Wind charges used") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : count(p.extra().windCharges()); }
    },

    POTS_LEFT(Section.POTS, "Pots left") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : count(p.extra().potsLeft()); }
    },
    POT_ACCURACY(Section.POTS, "Pot accuracy") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null ? "-" : percent(p.extra().healPotsHit(), p.extra().healPots());
        }
    },
    HEALTH_PER_POT(Section.POTS, "Health per pot") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null ? "-" : ratio("%.1f ❤", p.extra().potHealed() / 2f, p.extra().healPots());
        }
    },

    CRYSTALS_PLACED(Section.CRYSTALS, "Crystals placed") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : count(p.extra().crystalsPlaced()); }
    },
    CRYSTALS_BROKEN(Section.CRYSTALS, "Crystals broken") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : count(p.extra().crystalsBroken()); }
    },
    ANCHORS_PLACED(Section.CRYSTALS, "Anchors placed") {
        String value(MatchStats m, PlayerStats p) { return p.extra() == null ? "-" : count(p.extra().anchorsPlaced()); }
    },
    RETOTEM_TIME(Section.CRYSTALS, "Avg. retotem time") {
        String value(MatchStats m, PlayerStats p) {
            return p.extra() == null || p.extra().retotemSeconds() < 0 ? "-" : String.format("%.2fs", p.extra().retotemSeconds());
        }
    },

    // Across matches. Only your own totals are known, so your opponent just gets the head-to-head record
    WIN_RATE(Section.RECORD, "Win rate") {
        String value(MatchStats m, PlayerStats p) {
            MatchRecord r = m.record();
            if (r == null || p == m.opponent() || r.wins() + r.losses() == 0) return "-";
            return percent(r.wins(), r.wins() + r.losses()) + " (" + score(r.wins(), r.losses()) + ")";
        }
    },
    WIN_STREAK(Section.RECORD, "Win streak") {
        String value(MatchStats m, PlayerStats p) {
            return m.record() == null || p == m.opponent() ? "-" : count(m.record().streak());
        }
    },
    HEAD_TO_HEAD(Section.RECORD, "Head to head") {
        String value(MatchStats m, PlayerStats p) {
            MatchRecord r = m.record();
            if (r == null) return "-";
            return p == m.opponent() ? score(r.opponentLosses(), r.opponentWins()) : score(r.opponentWins(), r.opponentLosses());
        }
    },
    GAMEMODE_RECORD(Section.RECORD, "In this gamemode") {
        String value(MatchStats m, PlayerStats p) {
            MatchRecord r = m.record();
            return r == null || p == m.opponent() || r.gamemodeWins() < 0 ? "-" : score(r.gamemodeWins(), r.gamemodeLosses());
        }
    };

    public enum Section {
        HITS("Hits"),
        DAMAGE("Damage"),
        SHIELDS("Shields"),
        BLOCKS("Blocks"),
        CONSUMABLES("Consumables"),
        ACCURACY("Accuracy & CPS"),
        MACE("Mace"),
        POTS("Pots"),
        CRYSTALS("Crystals"),
        RECORD("Record");

        public final String title;

        Section(String title) {
            this.title = title;
        }
    }

    public final Section section;
    public final String label;

    Stat(Section section, String label) {
        this.section = section;
        this.label = label;
    }

    /** The value for one side of the match ("-" when it was not recorded). */
    abstract String value(MatchStats match, PlayerStats side);

    public String valueOf(MatchStats match, PlayerStats side) {
        return side == null ? "-" : value(match, side);
    }

    private static String count(int value) {
        return value < 0 ? "-" : String.valueOf(value);
    }

    /** "-" when there is nothing to divide by. */
    private static String ratio(String format, float amount, int per) {
        return amount < 0 || per <= 0 ? "-" : String.format(format, amount / per);
    }

    private static String percent(int part, int whole) {
        return part < 0 || whole <= 0 ? "-" : String.format("%.0f%%", Math.min(100f, part * 100f / whole));
    }

    private static String score(int wins, int losses) {
        return wins + "W " + losses + "L";
    }

    private static String hearts(float health) {
        return health < 0 ? "-" : String.format("%.1f ❤", health / 2f);
    }
}
