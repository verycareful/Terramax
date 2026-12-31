// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.world.DimensionBounds;
import com.fury.terramax.mixin.NoiseRouterDataAccessor;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.NoiseRouterData;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/** Vanilla's caves under Terramax's ground. */
final class TerramaxCaves {
	/** Vanilla's values: the density up to which only entrances cut the ground, and below any. */
	private static final float NEAR_SURFACE = 1.5625F;
	private static final float LOWEST = -1000000.0F;

	private static final float ENTRANCE_STRENGTH = 5.0F;
	private static final float STRENGTH = 0.64F;

	/** Vanilla works its caves out at the corners of such cells. */
	private static final int CELL_XZ = 4;
	private static final int CELL_Y = 8;

	/** Blocks over which caves close toward the bottom of the world, and the density there. */
	private static final int FLOOR_BLOCKS = 24;
	private static final float FLOOR_DENSITY = 0.1171875F;

	private TerramaxCaves() {
	}

	/**
	 * Density of the rock with its caves, without regard to where the ground ends.
	 *
	 * @param ground       density of the ground without caves
	 * @param aboveCeiling density that rises from zero at the height caves may reach
	 */
	static DensityFunction density(
			final BootstrapContext<?> context, final DensityFunction ground, final DensityFunction aboveCeiling) {
		HolderGetter<DensityFunction> functions = context.lookup(Registries.DENSITY_FUNCTION);
		HolderGetter<NormalNoise> noises = context.lookup(Registries.NOISE);

		DensityFunction caves = DensityFunctions.rangeChoice(ground, LOWEST, NEAR_SURFACE,
				vanilla(functions, "entrances").mul(ENTRANCE_STRENGTH),
				NoiseRouterDataAccessor.terramax$underground(functions, noises, ground));
		DensityFunction closedBelow = DensityFunctions.lerp(
				DensityFunctions.yClampedGradient(
						DimensionBounds.MIN_Y, DimensionBounds.MIN_Y + FLOOR_BLOCKS, 0.0F, 1.0F),
				FLOOR_DENSITY, caves);
		DensityFunction smooth = DensityFunctions.interpolated(
				closedBelow.mul(STRENGTH), CELL_XZ, CELL_Y).squeeze();

		return DensityFunctions.max(
				DensityFunctions.min(smooth, vanilla(functions, "noodle")), aboveCeiling);
	}

	/** Caves need the ceiling only at the corners of their cells. */
	static DensityFunction betweenCells(final DensityFunction perColumn) {
		return DensityFunctions.interpolated(perColumn, CELL_XZ, 1);
	}

	private static DensityFunction vanilla(final HolderGetter<DensityFunction> functions, final String cave) {
		return NoiseRouterData.getFunction(functions, ResourceKey.create(
				Registries.DENSITY_FUNCTION, Identifier.withDefaultNamespace("overworld/caves/" + cave)));
	}
}
