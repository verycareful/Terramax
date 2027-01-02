// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.DeferredOrigin;
import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.datafixers.util.Pair;

import java.util.function.Predicate;
import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Answers with a deferred origin where one was set, which only Terramax worlds do, and lays out
 * strongholds there without looking at the land.
 */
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

	/**
	 * Leaves each stronghold where its ring puts it. The search for a biome it prefers would solve
	 * ground at all 128 of them, many kilometres out.
	 */
	@WrapOperation(method = "lambda$generateRingPositions$0", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/BiomeSource;findBiomeHorizontal(IIIILjava/util/function/Predicate;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/levelgen/RandomState;)Lcom/mojang/datafixers/util/Pair;"))
	private @Nullable Pair<BlockPos, Holder<Biome>> terramax$keepRingPosition(
			final BiomeSource source, final int x, final int y, final int z, final int radius,
			final Predicate<Holder<Biome>> preferred, final RandomSource random, final RandomState randomState,
			final Operation<Pair<BlockPos, Holder<Biome>>> original) {
		return source instanceof TerramaxBiomeSource
				? null : original.call(source, x, y, z, radius, preferred, random, randomState);
	}
}
