// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.pause.Arrivals;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Keeps entities in a portal until there is land at its other end. */
@Mixin(Entity.class)
abstract class EntityMixin {
	@WrapOperation(method = "handlePortal", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/entity/PortalProcessor;processPortalTeleportation(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Z)Z"))
	private boolean terramax$awaitLand(
			final PortalProcessor portal, final ServerLevel level, final Entity self, final boolean allowed,
			final Operation<Boolean> original) {
		return original.call(portal, level, self, allowed) && !Arrivals.mustWait(level, self, portal);
	}
}
