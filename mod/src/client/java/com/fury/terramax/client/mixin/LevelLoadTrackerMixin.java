// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.mixin;

import com.fury.terramax.client.loading.LoadFocus;

import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Remembers where chunks are loaded. The game only passes it on. */
@Mixin(LevelLoadTracker.class)
abstract class LevelLoadTrackerMixin implements LoadFocus.Holder {
	/** Written by the server's thread. */
	@Unique
	private volatile @Nullable LoadFocus terramax$focus;

	@Inject(method = "updateFocus", at = @At("TAIL"))
	private void terramax$rememberFocus(
			final ResourceKey<Level> dimension, final ChunkPos chunkPos, final CallbackInfo callback) {
		terramax$focus = new LoadFocus(dimension, chunkPos);
	}

	@Override
	public @Nullable LoadFocus terramax$focus() {
		return terramax$focus;
	}
}
