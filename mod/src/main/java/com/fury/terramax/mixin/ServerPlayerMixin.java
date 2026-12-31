// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.pause.SafePause;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;

import net.minecraft.server.level.ServerPlayer;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Nothing hurts a player who waits for land. */
@Mixin(ServerPlayer.class)
abstract class ServerPlayerMixin {
	@ModifyReturnValue(method = "isInvulnerableTo", at = @At("RETURN"))
	private boolean terramax$keepSafe(final boolean invulnerable) {
		ServerPlayer self = (ServerPlayer) (Object) this;

		return invulnerable || self.connection != null && SafePause.isHeld(self.connection);
	}
}
