// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.pause.Arrivals;
import com.fury.terramax.pause.SafePause;

import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Leaves a player who waits for land where they are. */
@Mixin(ServerGamePacketListenerImpl.class)
abstract class ServerGamePacketListenerImplMixin {
	@Unique
	private static final String TERRAMAX$ON_SERVER_THREAD =
			"Lnet/minecraft/network/protocol/PacketUtils;ensureRunningOnSameThread(Lnet/minecraft/network/protocol/Packet;Lnet/minecraft/network/PacketListener;Lnet/minecraft/server/level/ServerLevel;)V";

	@Shadow
	public ServerPlayer player;

	/** The respawn asked for while its land is made. */
	@Unique
	private ServerboundClientCommandPacket terramax$respawn;

	@Unique
	private ServerGamePacketListenerImpl terramax$self() {
		return (ServerGamePacketListenerImpl) (Object) this;
	}

	/** False tells the caller that the player is still connected. */
	@Inject(method = "tickPlayer", at = @At("HEAD"), cancellable = true)
	private void terramax$awaitLand(final CallbackInfoReturnable<Boolean> callback) {
		if (SafePause.holdsBack(player)) {
			callback.setReturnValue(false);
			return;
		}

		if (terramax$respawn != null) {
			ServerboundClientCommandPacket asked = terramax$respawn;
			terramax$respawn = null;
			terramax$self().handleClientCommand(asked);
		}
	}

	/** Every step a player takes goes through here, also the one with which a client confirms a teleport. */
	@Inject(method = "handlePlayerPositionChange", at = @At("HEAD"), cancellable = true)
	private void terramax$stayPut(final CallbackInfo callback) {
		if (SafePause.holdsBack(player)) {
			callback.cancel();
		}
	}

	@Inject(method = "handleMoveVehicle", cancellable = true,
			at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = TERRAMAX$ON_SERVER_THREAD))
	private void terramax$stayPutRiding(final ServerboundMoveVehiclePacket packet, final CallbackInfo callback) {
		if (SafePause.isHeld(terramax$self())) {
			callback.cancel();
		}
	}

	@Inject(method = "handleClientCommand", cancellable = true,
			at = @At(value = "INVOKE", shift = At.Shift.AFTER, target = TERRAMAX$ON_SERVER_THREAD))
	private void terramax$respawnOnLand(final ServerboundClientCommandPacket packet, final CallbackInfo callback) {
		if (packet.getAction() == ServerboundClientCommandPacket.Action.PERFORM_RESPAWN
				&& (player.wonGame || player.isDeadOrDying()) && Arrivals.mustWaitToRespawn(player)) {
			terramax$respawn = packet;
			callback.cancel();
		}
	}
}
