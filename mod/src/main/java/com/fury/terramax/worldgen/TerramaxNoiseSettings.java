// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.world.DimensionBounds;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.material.MaterialRules;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;

/**
 * The noise settings of a new Terramax world: rock up to the terrain's surface with
 * caves in it, water up to the sea.
 */
public final class TerramaxNoiseSettings {
	/**
	 * Blocks over which density rises by one.
	 *
	 * <p>Sets how far a structure's own density reaches into the ground around it. About
	 * vanilla's slope near the surface.
	 */
	private static final float TRANSITION_BLOCKS = 8.0F;

	/** Blocks from the bottom of the world to the lowest layer free of bedrock. */
	private static final int BEDROCK_THICKNESS = 5;

	private TerramaxNoiseSettings() {
	}

	public static NoiseGeneratorSettings create(final BootstrapContext<?> context) {
		DensityFunction surface = inGameHeights(TerrainFunction.Field.SURFACE);
		DensityFunction waterLevel = inGameHeights(TerrainFunction.Field.WATER_LEVEL);

		return new NoiseGeneratorSettings(
				NoiseSettings.create(DimensionBounds.MIN_Y, DimensionBounds.HEIGHT),
				RockBlocks.FILL,
				Blocks.WATER.defaultBlockState(),
				router(context, surface),
				Holder.direct(MaterialRules.sequence(
						bedrockFloor(), CoverRule.current(), RockRule.current())),
				List.of(),
				DimensionBounds.SEA_LEVEL,
				false,
				Optional.empty(),
				false,
				new NoiseGeneratorSettings.DebugFunctions(List.of(
						new NoiseGeneratorSettings.DebugFunctionEntry("Surface", surface),
						new NoiseGeneratorSettings.DebugFunctionEntry("Water", waterLevel))));
	}

	/** Solid at the bottom, thinning out over a few blocks. */
	private static MaterialRule bedrockFloor() {
		return MaterialRules.ifTrue(
				MaterialRules.verticalGradient("bedrock_floor",
						VerticalAnchor.bottom(), VerticalAnchor.aboveBottom(BEDROCK_THICKNESS)),
				MaterialRules.state(Blocks.BEDROCK.defaultBlockState()));
	}

	private static NoiseRouter router(final BootstrapContext<?> context, final DensityFunction surface) {
		DensityFunction ground = surface.sub(blockCentreHeight()).div(TRANSITION_BLOCKS);
		DensityFunction ceiling = TerramaxCaves.betweenCells(inGameHeights(TerrainFunction.Field.CAVE_CEILING));
		DensityFunction aboveCeiling = blockCentreHeight().sub(ceiling).div(TRANSITION_BLOCKS);

		return new NoiseRouter(
				DensityFunctions.zero(), DensityFunctions.zero(), DensityFunctions.zero(),
				DensityFunctions.zero(), DensityFunctions.zero(), DensityFunctions.zero(),
				surface,
				DensityFunctions.min(ground, TerramaxCaves.density(context, ground, aboveCeiling))
						.add(DensityFunctions.beardifier()));
	}

	/**
	 * Height of a block's middle.
	 *
	 * <p>A block is solid when its middle is, so the ground stands within half a block of the
	 * terrain rather than up to a whole block above it.
	 */
	private static DensityFunction blockCentreHeight() {
		return DensityFunctions.yClampedGradient(
				DimensionBounds.MIN_Y, DimensionBounds.TOP_Y,
				DimensionBounds.MIN_Y + TerrainColumns.BLOCK_CENTRE,
				DimensionBounds.TOP_Y + TerrainColumns.BLOCK_CENTRE);
	}

	/** Terrain is measured from the sea, the game from its own zero. */
	private static DensityFunction inGameHeights(final TerrainFunction.Field field) {
		return TerrainFunction.current(field).add(DimensionBounds.SEA_LEVEL);
	}
}
