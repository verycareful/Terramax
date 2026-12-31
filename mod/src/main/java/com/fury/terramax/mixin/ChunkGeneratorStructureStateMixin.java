// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.DeferredOrigin;

import java.util.function.Supplier;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Answers with a deferred origin where one was set, which only Terramax worlds do. */
@Mixin(ChunkGeneratorStructureState.class)
abstract class ChunkGeneratorStructureStateMixin implements DeferredOrigin {
	@Unique
	private @Nullable Supplier<ChunkPos> terramax$origin;

	@Override
	public void terramax$deferOrigin(final Supplier<ChunkPos> origin) {
		terramax$origin = origin;
	}

	@Inject(method = "getDimensionOrigin", at = @At("HEAD"), cancellable = true)
	private void terramax$findOrigin(final CallbackInfoReturnable<ChunkPos> callback) {
		if (terramax$origin != null) {
			callback.setReturnValue(terramax$origin.get());
		}
	}
}
