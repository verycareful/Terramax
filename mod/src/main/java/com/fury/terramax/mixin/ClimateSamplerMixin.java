// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerrainColumns;
import com.fury.terramax.worldgen.TerrainSource;

import net.minecraft.world.level.biome.Climate;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/** Lets a biome source reach its world's terrain from the one thing it is given to sample. */
@Mixin(Climate.Sampler.class)
abstract class ClimateSamplerMixin implements TerrainSource, TerrainSource.Carrier {
	@Unique
	private @Nullable TerrainSource terramax$source;

	@Override
	public void terramax$carry(final TerrainSource source) {
		terramax$source = source;
	}

	@Override
	public TerrainColumns terramax$columns(final int generationVersion) {
		if (terramax$source == null) {
			throw new IllegalStateException("This climate sampler belongs to no world");
		}

		return terramax$source.terramax$columns(generationVersion);
	}
}
