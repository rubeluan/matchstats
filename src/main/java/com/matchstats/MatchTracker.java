package com.matchstats;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.hurtingprojectile.windcharge.WindCharge;
import net.minecraft.world.entity.projectile.throwableitemprojectile.AbstractThrownPotion;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * Tracks one 1v1 fight at a time, for you and your opponent, using only what the server shows your client.
 * Start: you hit another player. End: you die (Loss), they die (Win),
 * a server kill message names you both (victim first, as in vanilla and duel servers),
 * or they disappear from your world / you change worlds (Ended).
 */
public final class MatchTracker {
    private static final long NEVER = -1_000_000L;

    /** A hurt animation within this many ticks of an attack/swing counts as that player's hit. */
    private static final int HIT_WINDOW_TICKS = 4;
    /** Shield stun: a hit landed at most this many ticks after breaking the shield. */
    private static final int SHIELD_STUN_TICKS = 6;
    /** Stun web: a cobweb placed at most this many ticks after breaking the shield. */
    private static final int STUN_WEB_TICKS = 20;
    /** Pearl catch: a hit landed at most this many ticks after your pearl landed. */
    private static final int PEARL_CATCH_TICKS = 20;
    /** Lunge swap: a spear<->mace switch at most this many ticks from the attack. */
    private static final int LUNGE_SWAP_TICKS = 2;
    /** How long after an attack its hit may still show up. */
    private static final int ATTACK_RESOLVE_TICKS = 6;
    /** Survival reach; hits from further away count as reach hits (spear swaps). */
    private static final double NORMAL_REACH = 3.0;
    /** Attack/shield sounds play at the player's feet; this is how close one must be to count for them. */
    private static final double SOUND_MATCH_DISTANCE = 2.0;
    /** Your own attack's sounds only come back after your ping, so allow more time for them. */
    private static final int OWN_ATTACK_ECHO_TICKS = 10;
    /** A smash sound and the damage it did arrive at most this many ticks apart. */
    private static final int SMASH_DAMAGE_TICKS = 2;
    /** Splash potions reach this far. */
    private static final double SPLASH_RANGE = 4.0;
    private static final int POT_HEAL_TICKS = 4;
    /** How close the opponent must be to a crystal for their swing to have broken it. */
    private static final double CRYSTAL_BREAK_DISTANCE = 7.0;
    /** They hit you at most this long before you hit back: that was the first hit of the match. */
    private static final int FIRST_HIT_TICKS = 100;
    private static final byte TOTEM_POP_EVENT = 35;
    private static final int LINK_CAPTURE_TICKS = 15 * 20;
    private static final int MAX_LINKS = 4;

    private static final Set<Item> SPEARS = Set.of(
            Items.WOODEN_SPEAR, Items.STONE_SPEAR, Items.COPPER_SPEAR, Items.IRON_SPEAR,
            Items.GOLDEN_SPEAR, Items.DIAMOND_SPEAR, Items.NETHERITE_SPEAR);

    private static long tick;
    private static boolean active;
    private static Player opponent;
    private static ClientLevel matchLevel;
    private static long startTick;

    private static Side me = new Side();
    private static Side them = new Side();

    /** Another player joined the fight (2v2, team fight): the match isn't saved. */
    private static boolean teamFight;
    /** Ticks the opponent was / wasn't in the tab list; bots (NPCs) usually aren't. */
    private static int opponentInTabTicks, opponentTrackedTicks;
    /** hurtTime of other nearby players last tick, by entity id. */
    private static final Map<Integer, Integer> bystanderHurtTimes = new HashMap<>();
    /** A third player this close who gets hurt or swings means a team fight. */
    private static final double TEAM_FIGHT_DISTANCE = 16.0;
    private static final double TEAM_SWING_DISTANCE = 6.0;
    private static final Pattern BOT_MODE = Pattern.compile("(?i)\\bbots?\\b");
    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("matchstats");
    /** Ender pearls in flight, by entity id, and whose they are. */
    private static final Map<Integer, Side> pearls = new HashMap<>();

    /** Healing and other splash potions in flight, by entity id, and whose they are. */
    private static final Map<Integer, Side> potions = new HashMap<>();
    /** End crystals you attacked, by entity id. */
    private static final Set<Integer> attackedCrystals = new HashSet<>();

    /** Who landed the first hit of this match; null until someone does. */
    private static Side firstHitter;
    /** The last player who hurt you while no match was running. */
    private static Entity lastAggressor;
    private static long lastAggressorTick = NEVER;
    private static long lastEndTick = NEVER;

    private static MatchStats pendingScreen;
    /** Stats on screen until the player closes them; reopened if a loading screen replaces them. */
    private static MatchStats shownStats;

    /** Gamemode messages: "You have joined the unranked Spear Mace queue.", "Kit: NoDebuff", "Ladder: Sumo"... */
    private static final Pattern QUEUE_MODE = Pattern.compile("(?i)\\bjoined the (.+?) queue\\b");
    private static final Pattern LABELED_MODE = Pattern.compile("(?i)^\\W*(?:kit|ladder|mode|game ?mode)\\s*[:»►>\\-]\\s*(.+)$");
    /** A gamemode said up to this long before a match counts for it (queues can take a while). */
    private static final int GAMEMODE_MAX_AGE_TICKS = 10 * 60 * 20;

    private static String recentGamemode;
    private static long recentGamemodeTick = NEVER;
    private static String matchGamemode;

    /** Inventory links seen during the current match. */
    private static final List<ServerLink> matchLinks = new ArrayList<>();
    /** The match that just ended, still collecting links until linkCaptureUntil. */
    private static MatchStats lastEnded;
    private static long linkCaptureUntil = -1;

    /** Everything tracked for one player during a match. */
    private static final class Side {
        int clicks, hitsLanded, combo, longestCombo;
        int critHits, sweepHits, knockbackHits, reachHits;
        int lungeSwapAttempts, lungeSwapHits, pearlCatches;
        int shieldBreaks, shieldStuns, stunWebs;
        int blocksPlaced, watersPlaced, cobwebsPlaced;
        int potsUsed, gapplesEaten, totemsPopped;
        float damageDealt, damageHealed;

        float lastTotalHealth, lastHealth;
        int lastHurtTime;
        long lastAttackTick = NEVER;
        double lastAttackDistance;
        long shieldBreakTick = NEVER;
        boolean stunUsed, webUsed;
        long pearlLandTick = NEVER;

        ItemStack lastMain = ItemStack.EMPTY, lastOff = ItemStack.EMPTY;
        int lastSelectedSlot = -1;
        boolean wasUsingItem;

        int combos, sprintHits, hitsBlocked, smashHits, windCharges;
        float biggestHit, hitDamage, damageBlocked, highestFall, biggestSmash;
        float lowestHealth = Float.MAX_VALUE;
        int potsLeft = -1, healPots, healPotsHit;
        float potHealed;
        long potHealUntil = NEVER;
        int crystalsPlaced, crystalsBroken, anchorsPlaced;

        boolean lastAttackSprinting, wasSprinting;
        ItemStack lastAttackWeapon = ItemStack.EMPTY;
        long lastMaceAttackTick = NEVER, smashTick = NEVER, lastLossTick = NEVER;
        double lastMaceFall, fall, peakY, lastY;
        float lastLoss;

        /** Totem pop -> both hands without a totem -> a totem in hand again. */
        boolean awaitingTotem, handsWithoutTotem;
        long popTick = NEVER;
        int retotems, retotemTicks;

        /** Recent attacks, spear<->mace switches and attacks that landed, for lunge swap accuracy. */
        final Deque<Long> attackTicks = new ArrayDeque<>();
        final List<Long> weaponSwapTicks = new ArrayList<>();
        final Set<Long> landedAttackTicks = new HashSet<>();

        /** Last non-empty item seen in each armor/hand slot (servers often strip gear on death). */
        final Map<EquipmentSlot, ItemStack> gear = new EnumMap<>(EquipmentSlot.class);

        void begin(Player player) {
            lastTotalHealth = player.getHealth() + player.getAbsorptionAmount();
            lastHealth = player.getHealth();
            lastHurtTime = player.hurtTime;
            lastMain = player.getMainHandItem().copy();
            lastOff = player.getOffhandItem().copy();
            wasUsingItem = player.isUsingItem();
            wasSprinting = player.isSprinting();
            lowestHealth = player.getHealth();
            peakY = lastY = player.getY();
            if (player instanceof LocalPlayer local) lastSelectedSlot = local.getInventory().getSelectedSlot();
            captureGear(player);
        }

        void captureGear(Player player) {
            for (EquipmentSlot slot : StatsScreen.GEAR_SLOTS) {
                ItemStack stack = player.getItemBySlot(slot);
                if (!stack.isEmpty()) gear.put(slot, stack.copy());
            }
        }

        PlayerStats snapshot() {
            return new PlayerStats(clicks, hitsLanded, longestCombo, critHits, sweepHits, knockbackHits, reachHits,
                    lungeSwapAttempts, lungeSwapHits, pearlCatches, damageDealt, damageHealed,
                    shieldBreaks, shieldStuns, stunWebs, blocksPlaced, watersPlaced, cobwebsPlaced,
                    potsUsed, gapplesEaten, totemsPopped, extraSnapshot());
        }

        private ExtraStats extraSnapshot() {
            return new ExtraStats(firstHitter == null ? -1 : firstHitter == this ? 1 : 0,
                    combos, sprintHits, biggestHit, hitDamage, lowestHealth, hitsBlocked, damageBlocked,
                    smashHits, highestFall, biggestSmash, windCharges,
                    potsLeft, healPots, healPotsHit, potHealed, crystalsPlaced, crystalsBroken, anchorsPlaced,
                    retotems == 0 ? -1f : retotemTicks / 20f / retotems);
        }
    }

    private MatchTracker() {}

    // ---- Events from the game -------------------------------------------------------------------------

    /** You hit an entity: may start a match, and marks your attack on the opponent. */
    public static void onAttack(Player attacker, Entity target) {
        Minecraft mc = Minecraft.getInstance();
        if (attacker != mc.player) return;
        if (active && target instanceof EndCrystal) attackedCrystals.add(target.getId());
        if (!(target instanceof Player targetPlayer)) return;
        if (!MatchStatsConfig.get().enabled) return;

        if (!active) {
            start(mc.player, targetPlayer);
        } else if (targetPlayer != opponent) {
            teamFight = true; // you hit someone else too
        }
        if (targetPlayer == opponent) {
            recordAttack(me, mc.player, opponent);
        }
    }

    /** Your spear jab (a piercing attack, which hits whatever is in its line rather than one target). */
    public static void onPiercingAttack() {
        Player self = Minecraft.getInstance().player;
        if (!active || self == null) return;
        recordAttack(me, self, opponent);
    }

    /** Called from MinecraftMixin on every attack click. */
    public static void onClick() {
        if (active) me.clicks++;
    }

    /** A player swung their arm (from the server): the opponent's clicks and attacks. */
    public static void onSwing(Entity entity) {
        Player self = Minecraft.getInstance().player;
        if (!active || self == null) return;
        if (entity != opponent) {
            if (isBystanderFighter(entity, self) && entity.distanceTo(self) <= TEAM_SWING_DISTANCE) teamFight = true;
            return;
        }
        them.clicks++;
        recordAttack(them, opponent, self);
    }

    /** Crit particles on an entity (from the server): whoever hit it landed a crit. */
    public static void onCrit(Entity victim) {
        if (!active) return;
        if (victim == opponent) {
            me.critHits++;
        } else if (victim == Minecraft.getInstance().player) {
            them.critHits++;
        }
    }

    /** A sound from the server: sweep and knockback attacks, and shield breaks. */
    public static void onSound(SoundEvent sound, double x, double y, double z) {
        if (!active) return;
        if (sound == SoundEvents.MACE_SMASH_AIR || sound == SoundEvents.MACE_SMASH_GROUND
                || sound == SoundEvents.MACE_SMASH_GROUND_HEAVY) {
            onSmash(x, y, z);
            return;
        }
        Side side = sideNear(x, y, z);
        if (side == null) return;

        if (sound == SoundEvents.PLAYER_ATTACK_SWEEP) {
            side.sweepHits++;
        } else if (sound == SoundEvents.PLAYER_ATTACK_KNOCKBACK) {
            side.knockbackHits++;
        } else if (sound == SoundEvents.SHIELD_BREAK.value()) {
            // The sound plays at the shield's owner: the other player broke it
            Side breaker = side == me ? them : me;
            breaker.shieldBreaks++;
            breaker.shieldBreakTick = tick;
            breaker.stunUsed = false;
            breaker.webUsed = false;
        } else if (sound == SoundEvents.SHIELD_BLOCK.value()) {
            // Plays at the shield's owner, like the break sound
            side.hitsBlocked++;
            Side attacker = side == me ? them : me;
            if (opponent.distanceTo(Minecraft.getInstance().player) <= CRYSTAL_BREAK_DISTANCE) {
                side.damageBlocked += attackDamage(attacker == me ? me.lastAttackWeapon : them.lastMain);
            }
        }
    }

    /** A mace smash landed: yours if you just attacked with a mace, else your opponent's if they are near the sound. */
    private static void onSmash(double x, double y, double z) {
        Side side;
        double fall;
        if (tick - me.lastMaceAttackTick <= OWN_ATTACK_ECHO_TICKS) {
            side = me;
            fall = me.lastMaceFall;
            me.lastMaceAttackTick = NEVER; // one smash per attack
        } else if (opponent.position().distanceToSqr(x, y, z) <= 64) {
            side = them;
            fall = tick - them.lastMaceAttackTick <= 2 ? Math.max(them.fall, them.lastMaceFall) : them.fall;
        } else {
            return;
        }
        side.smashHits++;
        side.highestFall = Math.max(side.highestFall, (float) fall);
        side.smashTick = tick;
        Side victim = side == me ? them : me;
        if (tick - victim.lastLossTick <= SMASH_DAMAGE_TICKS) side.biggestSmash = Math.max(side.biggestSmash, victim.lastLoss);
    }

    /** Thrown potions, ender pearls and wind charges appearing in the world. */
    public static void onEntityLoad(Entity entity) {
        if (!active) return;
        if (entity instanceof AbstractThrownPotion potion) {
            Side owner = sideOf(potion.getOwner());
            if (owner != null) {
                owner.potsUsed++;
                potions.put(potion.getId(), owner);
            }
        } else if (entity instanceof WindCharge charge) {
            Side owner = sideOf(charge.getOwner());
            if (owner != null) owner.windCharges++;
        } else if (entity instanceof ThrownEnderpearl pearl) {
            Side owner = sideOf(pearl.getOwner());
            if (owner != null) pearls.put(pearl.getId(), owner);
        }
    }

    /** A pearl or potion that landed, or an end crystal that blew up. */
    public static void onEntityUnload(Entity entity) {
        Side owner = pearls.remove(entity.getId());
        if (owner != null && active) owner.pearlLandTick = tick;

        Side thrower = potions.remove(entity.getId());
        boolean attackedByMe = attackedCrystals.remove(entity.getId());
        // Not when it just went out of range or the world changed
        if (!active || entity.getRemovalReason() == null || !entity.getRemovalReason().shouldDestroy()) return;
        if (thrower != null && entity instanceof AbstractThrownPotion potion) {
            onPotionLanded(thrower, potion);
        } else if (entity instanceof EndCrystal) {
            if (attackedByMe) {
                me.crystalsBroken++;
            } else if (tick - them.lastAttackTick <= HIT_WINDOW_TICKS && opponent.distanceTo(entity) <= CRYSTAL_BREAK_DISTANCE) {
                them.crystalsBroken++;
            }
        }
    }

    /** Healing potions: did it reach its thrower? The health it gave shows up over the next ticks. */
    private static void onPotionLanded(Side thrower, AbstractThrownPotion potion) {
        PotionContents contents = potion.getItem().get(DataComponents.POTION_CONTENTS);
        if (contents == null) return;
        boolean heals = false;
        for (var effect : contents.getAllEffects()) {
            if (effect.is(MobEffects.INSTANT_HEALTH)) heals = true;
        }
        if (!heals) return;
        thrower.healPots++;
        Player player = thrower == me ? Minecraft.getInstance().player : opponent;
        if (player != null && player.distanceTo(potion) <= SPLASH_RANGE) {
            thrower.healPotsHit++;
            thrower.potHealUntil = tick + POT_HEAL_TICKS;
        }
    }

    /** Called from LivingEntityMixin when an entity event arrives from the server. */
    public static void onEntityEvent(LivingEntity entity, byte eventId) {
        if (!active || eventId != TOTEM_POP_EVENT) return;
        Side side = sideOf(entity);
        if (side == null) return;
        side.totemsPopped++;
        side.popTick = tick;
        side.awaitingTotem = true;
        side.handsWithoutTotem = false;
    }

    /**
     * Server (system) chat message: a kill message naming both players ends the match,
     * and "view inventory" links around a match are saved with it.
     */
    public static void onGameMessage(Component message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;

        String mode = gamemodeIn(message.getString());
        if (mode != null) {
            recentGamemode = mode;
            recentGamemodeTick = tick;
            if (active) matchGamemode = mode;
        }

        if (active && MatchStatsConfig.get().detectKillMessages) {
            String text = message.getString();
            int opponentAt = indexOfName(text, opponent.getName().getString());
            int meAt = indexOfName(text, mc.player.getName().getString());
            if (opponentAt >= 0 && meAt >= 0) {
                end(opponentAt < meAt ? "Win" : "Loss");
            }
        }

        if (active) {
            collectLinks(message, matchLinks);
        } else if (lastEnded != null && tick <= linkCaptureUntil) {
            if (collectLinks(message, lastEnded.serverLinks())) {
                MatchHistory.save();
            }
        }
    }

    /** Called when the player closes the stats screen themselves. */
    public static void onStatsClosed() {
        shownStats = null;
    }

    // ---- Every tick -------------------------------------------------------------------------------------

    public static void tick(Minecraft mc) {
        tick++;
        LocalPlayer self = mc.player;

        // Open the stats screen once nothing else (like the death screen) is open
        if (self != null && !self.isDeadOrDying() && mc.gui.screen() == null) {
            if (pendingScreen != null) {
                shownStats = pendingScreen;
                pendingScreen = null;
            }
            if (shownStats != null) {
                mc.gui.setScreen(new StatsScreen(shownStats, null, true));
            }
        }

        if (!active && self != null) {
            DamageSource source = self.getLastDamageSource();
            if (self.hurtTime > 0 && source != null && source.getEntity() instanceof Player player) {
                lastAggressor = player;
                lastAggressorTick = tick;
            }
        }
        if (!active || self == null) return;

        if (!MatchStatsConfig.get().enabled) {
            cancel();
            return;
        }

        watchBystanders(mc, self);
        opponentTrackedTicks++;
        if (mc.getConnection() != null && mc.getConnection().getPlayerInfo(opponent.getUUID()) != null) {
            opponentInTabTicks++;
        }

        // Duel servers often skip the death and just move you to another world
        if (opponent.isRemoved()
                || (MatchStatsConfig.get().endOnWorldChange
                    && (mc.level != matchLevel || mc.level.getEntity(opponent.getId()) != opponent))) {
            end("Ended");
            return;
        }

        update(me, them, self, true);
        update(them, me, opponent, false);
        resolveAttacks(me, false);
        resolveAttacks(them, false);

        if (self.isDeadOrDying()) {
            end("Loss");
        } else if (opponent.isDeadOrDying()) {
            end("Win");
        }
    }

    /** One player's per-tick changes: damage, healing, hits taken, items used. */
    private static void update(Side side, Side other, Player player, boolean isSelf) {
        float total = player.getHealth() + player.getAbsorptionAmount();
        if (total < side.lastTotalHealth) {
            float loss = side.lastTotalHealth - total;
            other.damageDealt += loss;
            if (tick - other.lastAttackTick <= HIT_WINDOW_TICKS) {
                other.hitDamage += loss;
                other.biggestHit = Math.max(other.biggestHit, loss);
            }
            if (tick - other.smashTick <= SMASH_DAMAGE_TICKS) other.biggestSmash = Math.max(other.biggestSmash, loss);
            side.lastLoss = loss;
            side.lastLossTick = tick;
        }
        side.lastTotalHealth = total;

        float health = player.getHealth();
        if (health > side.lastHealth) {
            side.damageHealed += health - side.lastHealth;
            if (tick <= side.potHealUntil) side.potHealed += health - side.lastHealth;
        }
        if (health > 0) side.lowestHealth = Math.min(side.lowestHealth, health);
        side.lastHealth = health;

        if (player.hurtTime > side.lastHurtTime && tick - other.lastAttackTick <= HIT_WINDOW_TICKS) {
            registerHit(other, side);
        }
        side.lastHurtTime = player.hurtTime;

        // Held items. Your own hotbar slot is known, so switching slots isn't mistaken for using an item
        int slot = isSelf ? ((LocalPlayer) player).getInventory().getSelectedSlot() : -1;
        ItemStack main = player.getMainHandItem();
        ItemStack off = player.getOffhandItem();
        if (!isSelf || slot == side.lastSelectedSlot) handChanged(side, side.lastMain, main);
        handChanged(side, side.lastOff, off);
        if (isLungeSwap(side.lastMain, main)) side.weaponSwapTicks.add(tick);

        side.lastMain = main.copy();
        side.lastOff = off.copy();
        side.lastSelectedSlot = slot;
        side.wasUsingItem = player.isUsingItem();
        side.wasSprinting = player.isSprinting();
        side.captureGear(player);

        // How far they have fallen: down from the highest point since they last stood or went up
        double y = player.getY();
        if (player.onGround() || y > side.lastY || player.isInWater() || player.onClimbable()) side.peakY = y;
        side.fall = side.peakY - y;
        side.lastY = y;

        if (side.awaitingTotem) {
            boolean holdsTotem = main.is(Items.TOTEM_OF_UNDYING) || off.is(Items.TOTEM_OF_UNDYING);
            if (!holdsTotem) {
                side.handsWithoutTotem = true;
            } else if (side.handsWithoutTotem) {
                side.retotems++;
                side.retotemTicks += (int) (tick - side.popTick);
                side.awaitingTotem = false;
            }
        }
        if (isSelf) countPotsLeft(side, player.getInventory());
    }

    /** Splash and lingering potions in your inventory. Several gone at once is the server clearing it, not you using them. */
    private static void countPotsLeft(Side side, Inventory inventory) {
        int pots = 0;
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (stack.is(Items.SPLASH_POTION) || stack.is(Items.LINGERING_POTION)) pots += stack.getCount();
        }
        if (pots >= side.potsLeft - 3) side.potsLeft = pots;
    }

    /** What a weapon hits for when fully charged, without crits or enchantments. */
    private static float attackDamage(ItemStack weapon) {
        ItemAttributeModifiers modifiers = weapon.get(DataComponents.ATTRIBUTE_MODIFIERS);
        return modifiers == null ? 1f : (float) modifiers.compute(Attributes.ATTACK_DAMAGE, 1.0, EquipmentSlot.MAINHAND);
    }

    /** What changed in one hand since last tick: water placed, a block placed, a gapple eaten. */
    private static void handChanged(Side side, ItemStack before, ItemStack now) {
        if (before.isEmpty()) return;
        if (before.is(Items.WATER_BUCKET) && now.is(Items.BUCKET)) {
            side.watersPlaced++;
            return;
        }
        boolean usedOne = (now.is(before.getItem()) && now.getCount() == before.getCount() - 1)
                || (before.getCount() == 1 && now.isEmpty());
        if (!usedOne) return;

        if (before.is(Items.GOLDEN_APPLE) || before.is(Items.ENCHANTED_GOLDEN_APPLE)) {
            if (side.wasUsingItem) side.gapplesEaten++;
        } else if (before.is(Items.END_CRYSTAL)) {
            side.crystalsPlaced++;
        } else if (before.getItem() instanceof BlockItem) {
            side.blocksPlaced++;
            if (before.is(Items.RESPAWN_ANCHOR)) side.anchorsPlaced++;
            if (before.is(Items.COBWEB)) {
                side.cobwebsPlaced++;
                if (!side.webUsed && tick - side.shieldBreakTick <= STUN_WEB_TICKS) {
                    side.stunWebs++;
                    side.webUsed = true;
                }
            }
        }
    }

    private static void recordAttack(Side side, Player attacker, Player target) {
        side.lastAttackTick = tick;
        side.lastAttackDistance = Math.sqrt(target.getBoundingBox().distanceToSqr(attacker.getEyePosition()));
        side.attackTicks.addLast(tick);
        // The opponent's sprint may already be reset by the hit itself when their swing arrives
        side.lastAttackSprinting = attacker.isSprinting() || (side == them && side.wasSprinting);
        side.lastAttackWeapon = attacker.getMainHandItem().copy();
        if (side.lastAttackWeapon.is(Items.MACE)) {
            side.lastMaceAttackTick = tick;
            side.lastMaceFall = side == me ? attacker.fallDistance : side.fall;
        }
    }

    private static void registerHit(Side attacker, Side victim) {
        attacker.hitsLanded++;
        if (firstHitter == null) firstHitter = attacker;
        if (attacker.lastAttackSprinting) attacker.sprintHits++;
        if (attacker.combo == 0) attacker.combos++;
        attacker.combo++;
        attacker.longestCombo = Math.max(attacker.longestCombo, attacker.combo);
        victim.combo = 0;
        attacker.landedAttackTicks.add(attacker.lastAttackTick);

        if (attacker.lastAttackDistance > NORMAL_REACH) attacker.reachHits++;

        long sinceBreak = attacker.lastAttackTick - attacker.shieldBreakTick;
        if (!attacker.stunUsed && sinceBreak >= 1 && sinceBreak <= SHIELD_STUN_TICKS) {
            attacker.shieldStuns++;
            attacker.stunUsed = true;
        }

        if (tick - attacker.pearlLandTick <= PEARL_CATCH_TICKS) {
            attacker.pearlCatches++;
            attacker.pearlLandTick = NEVER;
        }
    }

    /**
     * Lunge swap accuracy: an attack with a spear<->mace switch (Lunge spear) within 2 ticks is an attempt,
     * and it's a hit if that attack landed. Attacks are judged once their hit had time to show up.
     */
    private static void resolveAttacks(Side side, boolean all) {
        while (!side.attackTicks.isEmpty() && (all || tick - side.attackTicks.peekFirst() > ATTACK_RESOLVE_TICKS)) {
            long attack = side.attackTicks.pollFirst();
            Iterator<Long> swaps = side.weaponSwapTicks.iterator();
            while (swaps.hasNext()) {
                if (Math.abs(swaps.next() - attack) <= LUNGE_SWAP_TICKS) {
                    swaps.remove();
                    side.lungeSwapAttempts++;
                    if (side.landedAttackTicks.contains(attack)) side.lungeSwapHits++;
                    break;
                }
            }
        }
        side.weaponSwapTicks.removeIf(t -> tick - t > ATTACK_RESOLVE_TICKS + LUNGE_SWAP_TICKS + 2);
        side.landedAttackTicks.removeIf(t -> tick - t > 40);
    }

    private static boolean isLungeSwap(ItemStack before, ItemStack now) {
        return (isLungeSpear(before) && now.is(Items.MACE)) || (before.is(Items.MACE) && isLungeSpear(now));
    }

    private static boolean isLungeSpear(ItemStack stack) {
        return SPEARS.contains(stack.getItem())
                && stack.getEnchantments().keySet().stream().anyMatch(enchantment -> enchantment.is(Enchantments.LUNGE));
    }

    // ---- Team fights and bots ---------------------------------------------------------------------------

    /** A visible, non-spectator player other than you and your opponent. */
    private static boolean isBystanderFighter(Entity entity, Player self) {
        return entity instanceof Player player && player != self && player != opponent
                && !player.isSpectator() && !player.isInvisible() && player.isAlive();
    }

    /** Another player nearby getting hurt means someone else is fighting too (your teammate, a 2v2). */
    private static void watchBystanders(Minecraft mc, Player self) {
        Set<Integer> seen = new HashSet<>();
        for (Player player : mc.level.players()) {
            if (!isBystanderFighter(player, self) || player.distanceTo(self) > TEAM_FIGHT_DISTANCE) continue;
            seen.add(player.getId());
            Integer last = bystanderHurtTimes.put(player.getId(), player.hurtTime);
            if (last != null && player.hurtTime > last) teamFight = true;
        }
        bystanderHurtTimes.keySet().retainAll(seen);
    }

    /** Why this match shouldn't be saved, or null to save it. */
    private static String skipReason() {
        MatchStatsConfig config = MatchStatsConfig.get();
        if (config.ignoreTeamFights && teamFight) return "team fight";
        if (config.ignoreBots) {
            if (opponent.getUUID().version() == 2) return "bot"; // Citizens NPCs use version 2 UUIDs
            if (opponentTrackedTicks > 0 && opponentInTabTicks * 2 < opponentTrackedTicks) return "bot (not in tab list)";
            if (matchGamemode != null && BOT_MODE.matcher(matchGamemode).find()) return "bot gamemode";
        }
        return null;
    }

    // ---- Helpers ----------------------------------------------------------------------------------------

    private static Side sideOf(Entity entity) {
        if (entity == null) return null;
        if (entity == Minecraft.getInstance().player) return me;
        if (entity == opponent) return them;
        return null;
    }

    /** The player a sound played at (attack and shield sounds play at the player's feet). */
    private static Side sideNear(double x, double y, double z) {
        Player self = Minecraft.getInstance().player;
        if (self == null) return null;
        double toMe = self.position().distanceToSqr(x, y, z);
        double toThem = opponent.position().distanceToSqr(x, y, z);
        double max = SOUND_MATCH_DISTANCE * SOUND_MATCH_DISTANCE;
        if (toMe <= toThem && toMe <= max) return me;
        if (toThem < toMe && toThem <= max) return them;
        return null;
    }

    /** The gamemode a server message names, cleaned up ("[item/...]" icons and symbols removed), or null. */
    private static String gamemodeIn(String text) {
        for (String line : text.split("\n")) {
            Matcher matcher = QUEUE_MODE.matcher(line);
            if (!matcher.find()) {
                matcher = LABELED_MODE.matcher(line.trim());
                if (!matcher.find()) continue;
            }
            String mode = matcher.group(1)
                    .replaceAll("\\[[^\\]]*\\]", " ")
                    .replaceAll("[^\\p{L}\\p{N} +&'-]", " ")
                    .replaceAll("\\s+", " ")
                    .trim();
            if (mode.isEmpty() || mode.length() > 32) continue;
            return Character.toUpperCase(mode.charAt(0)) + mode.substring(1);
        }
        return null;
    }

    private static int indexOfName(String text, String name) {
        var matcher = Pattern.compile("(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])").matcher(text);
        return matcher.find() ? matcher.start() : -1;
    }

    /** Adds the message's clickable inventory commands to links; true if any were new. */
    private static boolean collectLinks(Component message, List<ServerLink> links) {
        Map<String, StringBuilder> found = new LinkedHashMap<>();
        message.visit((style, text) -> {
            if (style.getClickEvent() instanceof ClickEvent.RunCommand run) {
                found.computeIfAbsent(run.command(), command -> new StringBuilder()).append(text);
            }
            return Optional.empty();
        }, Style.EMPTY);

        boolean added = false;
        for (Map.Entry<String, StringBuilder> entry : found.entrySet()) {
            String command = entry.getKey().trim();
            String label = entry.getValue().toString().trim();
            if (command.isEmpty() || !ServerLink.looksLikeInventoryLink(command, label)) continue;
            if (links.size() >= MAX_LINKS || links.stream().anyMatch(link -> link.command().equals(command))) continue;
            links.add(new ServerLink(label.isEmpty() ? command : label, command));
            added = true;
        }
        return added;
    }

    /** Encodes gear with the item codec so the history file keeps enchantments, trims and names. */
    private static Map<String, JsonElement> encodeGear(Map<EquipmentSlot, ItemStack> gear) {
        Map<String, JsonElement> encoded = new LinkedHashMap<>();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return encoded;
        var ops = level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        for (Map.Entry<EquipmentSlot, ItemStack> entry : gear.entrySet()) {
            ItemStack.CODEC.encodeStart(ops, entry.getValue()).result()
                    .ifPresent(json -> encoded.put(entry.getKey().name(), json));
        }
        return encoded;
    }

    // ---- Match start / end ------------------------------------------------------------------------------

    public static void reset() {
        active = false;
        opponent = null;
        matchLevel = null;
        pendingScreen = null;
        shownStats = null;
        matchLinks.clear();
        lastEnded = null;
        lastAggressor = null;
        potions.clear();
        attackedCrystals.clear();
        pearls.clear();
        recentGamemode = null;
        recentGamemodeTick = NEVER;
        matchGamemode = null;
    }

    private static void start(LocalPlayer self, Player target) {
        active = true;
        opponent = target;
        matchLevel = Minecraft.getInstance().level;
        startTick = tick;

        me = new Side();
        them = new Side();
        me.begin(self);
        them.begin(target);
        boolean theyHitFirst = lastAggressor == target && tick - lastAggressorTick <= FIRST_HIT_TICKS
                && lastAggressorTick - lastEndTick > 60; // not a leftover from the match before
        firstHitter = theyHitFirst ? them : null;
        lastAggressor = null;
        potions.clear();
        attackedCrystals.clear();
        me.clicks = 1; // the click that started the match
        teamFight = false;
        opponentInTabTicks = 0;
        opponentTrackedTicks = 0;
        bystanderHurtTimes.clear();
        matchGamemode = tick - recentGamemodeTick <= GAMEMODE_MAX_AGE_TICKS ? recentGamemode : null;
        pearls.clear();
        matchLinks.clear();
        lastEnded = null;
    }

    /** Stops tracking the current match without saving it. */
    public static void cancel() {
        active = false;
        opponent = null;
        matchLevel = null;
        pearls.clear();
        matchLinks.clear();
        bystanderHurtTimes.clear();
    }

    private static void end(String result) {
        String skip = skipReason();
        if (skip != null) {
            LOGGER.info("Not saving the match vs {}: {}", opponent.getName().getString(), skip);
            cancel();
            return;
        }
        resolveAttacks(me, true);
        resolveAttacks(them, true);

        String opponentUuid = opponent.getUUID().toString();
        MatchRecord record = MatchRecords.add(result, opponentUuid, matchGamemode);
        MatchStats stats = new MatchStats(
                result,
                opponent.getName().getString(),
                (tick - startTick) / 20f,
                System.currentTimeMillis(),
                me.snapshot(),
                them.snapshot(),
                encodeGear(me.gear),
                encodeGear(them.gear),
                ServerLink.currentNetwork(),
                new ArrayList<>(matchLinks),
                Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID().toString(),
                opponentUuid,
                matchGamemode,
                record
        );
        matchLinks.clear();
        lastEnded = stats;
        lastEndTick = tick;
        linkCaptureUntil = tick + LINK_CAPTURE_TICKS;
        MatchHistory.add(stats);
        ServerIcons.saveCurrent(stats.server());
        if (MatchStatsConfig.get().showAfterMatch) {
            pendingScreen = stats;
        }
        pearls.clear();
        active = false;
        opponent = null;
        matchLevel = null;
    }
}
