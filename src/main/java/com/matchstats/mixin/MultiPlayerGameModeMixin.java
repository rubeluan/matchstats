package com.matchstats.mixin;

import com.matchstats.MatchTracker;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.item.component.PiercingWeapon;
import net.minecraft.world.item.component.SwingAnimation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Spear jabs don't go through the normal "attack entity" path (or Fabric's AttackEntityCallback):
 * they are piercing attacks. Count them as your attacks, for hits, reach hits and lunge swaps.
 */
@Mixin(MultiPlayerGameMode.class)
public abstract class MultiPlayerGameModeMixin {
    @Inject(method = "piercingAttack", at = @At("HEAD"))
    private void matchstats$onPiercingAttack(SwingAnimation animation, PiercingWeapon weapon, CallbackInfo ci) {
        MatchTracker.onPiercingAttack();
    }
}
