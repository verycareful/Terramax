package com.fury.terramax.worldgen;

import com.fury.terramax.core.world.DimensionBounds;

import java.util.List;
import java.util.Optional;

import net.minecraft.core.Holder;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.NoiseRouter;
import net.minecraft.world.level.levelgen.NoiseSettings;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunctions;
import net.minecraft.world.level.levelgen.material.MaterialRules;

/**
 * The noise settings of a new Terramax world: rock up to the terrain's surface, water up to
 * the sea.
 */
public final class TerramaxNoiseSettings {
	/**
	 * Blocks over which density rises by one.
	 *
	 * <p>Sets how far a structure's own density reaches into the ground around it. About
	 * vanilla's slope near the surface.
	 */
	private static final float TRANSITION_BLOCKS = 8.0F;

	/** From a block's lowest corner, which its coordinates name, to its middle. */
	private static final float BLOCK_CENTRE = 0.5F;

	/** Everything solid. The material rule repeats it, so the surface is bare rock too. */
	private static final BlockState ROCK = Blocks.STONE.defaultBlockState();

	private TerramaxNoiseSettings() {
	}

	public static NoiseGeneratorSettings create() {
		DensityFunction surface = inGameHeights(TerrainFunction.Field.SURFACE);
		DensityFunction waterLevel = inGameHeights(TerrainFunction.Field.WATER_LEVEL);

		return new NoiseGeneratorSettings(
				NoiseSettings.create(DimensionBounds.MIN_Y, DimensionBounds.HEIGHT),
				ROCK,
				Blocks.WATER.defaultBlockState(),
				router(surface),
				Holder.direct(MaterialRules.state(ROCK)),
				List.of(),
				DimensionBounds.SEA_LEVEL,
				false,
				Optional.empty(),
				false,
				new NoiseGeneratorSettings.DebugFunctions(List.of(
						new NoiseGeneratorSettings.DebugFunctionEntry("Surface", surface),
						new NoiseGeneratorSettings.DebugFunctionEntry("Water", waterLevel))));
	}

	private static NoiseRouter router(final DensityFunction surface) {
		return new NoiseRouter(
				DensityFunctions.zero(), DensityFunctions.zero(), DensityFunctions.zero(),
				DensityFunctions.zero(), DensityFunctions.zero(), DensityFunctions.zero(),
				surface,
				surface.sub(blockCentreHeight()).div(TRANSITION_BLOCKS)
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
				DimensionBounds.MIN_Y + BLOCK_CENTRE, DimensionBounds.TOP_Y + BLOCK_CENTRE);
	}

	/** Terrain is measured from the sea, the game from its own zero. */
	private static DensityFunction inGameHeights(final TerrainFunction.Field field) {
		return TerrainFunction.current(field).add(DimensionBounds.SEA_LEVEL);
	}
}
