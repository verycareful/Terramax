// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.steps;

import com.fury.terramax.height.Heights;
import com.fury.terramax.height.TallWorldType;

import net.minecraft.init.Biomes;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.biome.BiomeProvider;
import net.minecraft.world.biome.BiomeProviderSingle;
import net.minecraft.world.gen.IChunkGenerator;

/** Plains with three towers and a high plateau, in a world of the full height. */
final class StepsWorldType extends WorldType implements TallWorldType {
	private static final int OVERWORLD = 0;

	StepsWorldType() {
		super("steps");
	}

	@Override
	public int worldHeight(int dimension) {
		return dimension == OVERWORLD ? Heights.MAX : Heights.VANILLA;
	}

	@Override
	public BiomeProvider getBiomeProvider(World world) {
		return new BiomeProviderSingle(Biomes.PLAINS);
	}

	@Override
	public IChunkGenerator getChunkGenerator(World world, String options) {
		return new StepsGenerator(world);
	}
}
