// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.world.DimensionBounds;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

import org.jspecify.annotations.Nullable;

/**
 * What fills the open space of a Terramax world: rivers, lakes and the sea, and lava at the very
 * bottom. Caves are dry, also under the sea.
 *
 * <p>Remembers the last column, since the game asks block by block down each one. Belongs to one
 * chunk and its thread.
 */
public final class TerramaxFluids implements Aquifer.FluidPicker {
	/**
	 * Lava fills open space below this height, and water from here up.
	 *
	 * <p>Vanilla draws the line at -54. Between a quarter and a third of the sea floor here
	 * lies deeper than that, and would be covered in lava.
	 */
	private static final int LAVA_LEVEL = -236;

	private static final Aquifer.FluidStatus LAVA =
			new Aquifer.FluidStatus(LAVA_LEVEL, Blocks.LAVA.defaultBlockState());

	/** No water, as in a cave. */
	private static final Aquifer.FluidStatus DRY =
			new Aquifer.FluidStatus(DimensionBounds.MIN_Y, Blocks.WATER.defaultBlockState());

	private final TerrainColumns columns;
	private final Aquifer.FluidStatus sea;

	private int lastX;
	private int lastZ;

	/** The highest block of ground in the last column. */
	private int lastTop;

	/** The water of the last column, or null before the first. */
	private Aquifer.@Nullable FluidStatus lastWater;

	public TerramaxFluids(final TerrainColumns columns, final NoiseGeneratorSettings settings) {
		this.columns = columns;
		this.sea = new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());
	}

	@Override
	public Aquifer.FluidStatus computeFluid(final int blockX, final int blockY, final int blockZ) {
		if (blockY < LAVA_LEVEL) {
			return LAVA;
		}

		Aquifer.FluidStatus water = lastWater;

		if (water == null || blockX != lastX || blockZ != lastZ) {
			water = waterOf(blockX, blockZ);
			lastX = blockX;
			lastZ = blockZ;
			lastWater = water;
			lastTop = TerrainColumns.topBlockOf(columns.at(blockX, blockZ).surface());
		}

		// The topmost block of ground may be left open where the ground ends right in its middle.
		return blockY < lastTop ? DRY : water;
	}

	/** The water over the ground of a column. */
	private Aquifer.FluidStatus waterOf(final int blockX, final int blockZ) {
		TerrainColumn column = columns.at(blockX, blockZ);

		if (column.isDry()) {
			return DRY;
		}

		int level = TerrainColumns.topWaterBlockOf(column) + 1;

		return level == sea.fluidLevel() ? sea : new Aquifer.FluidStatus(level, sea.fluidType());
	}
}
