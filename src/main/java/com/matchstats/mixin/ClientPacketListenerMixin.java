package com.matchstats.mixin;

import com.matchstats.MatchTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundAnimatePacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSwingAnimationPacket;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Reads the server's swing, crit and sound packets for the match stats.
 * Packet handlers run first on the network thread (and get re-queued), so only act on the game thread.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Inject(method = "handleSwingAnimation", at = @At("HEAD"))
    private void matchstats$onSwing(ClientboundSwingAnimationPacket packet, CallbackInfo ci) {
        Entity entity = matchstats$entity(packet.entityId());
        if (entity != null) MatchTracker.onSwing(entity);
    }

    @Inject(method = "handleAnimate", at = @At("HEAD"))
    private void matchstats$onAnimate(ClientboundAnimatePacket packet, CallbackInfo ci) {
        if (packet.getAction() != ClientboundAnimatePacket.CRITICAL_HIT) return;
        Entity entity = matchstats$entity(packet.getId());
        if (entity != null) MatchTracker.onCrit(entity);
    }

    @Inject(method = "handleSoundEvent", at = @At("HEAD"))
    private void matchstats$onSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        MatchTracker.onSound(packet.getSound().value(), packet.getX(), packet.getY(), packet.getZ());
    }

    private static Entity matchstats$entity(int id) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.level == null) return null;
        return mc.level.getEntity(id);
    }
}
