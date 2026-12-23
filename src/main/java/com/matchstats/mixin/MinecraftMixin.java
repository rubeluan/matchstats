package com.matchstats.mixin;

import com.matchstats.MatchTracker;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Counts your attack clicks, for accuracy and CPS. */
@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Inject(method = "startAttack", at = @At("HEAD"))
    private void matchstats$onStartAttack(CallbackInfoReturnable<Boolean> cir) {
        MatchTracker.onClick();
    }
}
