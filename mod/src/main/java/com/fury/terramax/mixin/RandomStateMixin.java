// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerrainColumns;
import com.fury.terramax.worldgen.TerrainSource;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives a world's random state the terrain that its seed describes.
 *
 * <p>Built on first request, so a world with no Terramax density function never has any.
 */
@Mixin(RandomState.class)
abstract class RandomStateMixin implements TerrainSource {
	@Shadow
	@Final
	private long seed;

	@Unique
	private final Map<Integer, TerrainColumns> terramax$columnsByVersion = new ConcurrentHashMap<>();

	@Override
	public TerrainColumns terramax$columns(final int generationVersion) {
		return terramax$columnsByVersion.computeIfAbsent(
				generationVersion, version -> new TerrainColumns(seed, version));
	}

	@Inject(method = "createClimateSampler", at = @At("RETURN"))
	private void terramax$handOnTerrain(
			final SamplerContext context, final CallbackInfoReturnable<Climate.Sampler> callback) {
		((TerrainSource.Carrier) (Object) callback.getReturnValue()).terramax$carry(this);
	}
}
