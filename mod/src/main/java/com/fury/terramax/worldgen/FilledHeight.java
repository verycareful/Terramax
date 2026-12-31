// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.world.DimensionBounds;

import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jspecify.annotations.Nullable;

/**
 * How much of a chunk's height can hold anything but air.
 *
 * <p>The world is far taller than most of its ground, and the game asks for the density of
 * every block up to the top of whatever volume it is given.
 */
public final class FilledHeight {
	private FilledHeight() {
	}

	/**
	 * Cuts a chunk's volume off above its last block of rock or water, at a section boundary.
	 *
	 * <p>Exact rather than estimated: it reads every column, which the density functions are
	 * about to ask this thread for anyway.
	 *
	 * @param structures where structures may raise ground above the terrain, or null
	 */
	public static DensityVolume trim(
			final DensityVolume volume, final TerrainColumns columns, final int seaLevel,
			final @Nullable BoundingBox structures) {
		double highest = seaLevel;

		for (int z = 0; z < volume.sizeZ(); z++) {
			for (int x = 0; x < volume.sizeX(); x++) {
				TerrainColumn column = columns.at(volume.blockX(x), volume.blockZ(z));
				highest = Math.max(highest, DimensionBounds.SEA_LEVEL
						+ Math.max(column.surface(), column.waterLevel()));
			}
		}

		int top = Mth.ceil(highest);

		if (structures != null) {
			top = Math.max(top, structures.maxY() + 1);
		}

		int height = Mth.roundToward(top - volume.minBlockY(), SectionPos.SECTION_SIZE);

		return new DensityVolume(
				volume.sizeX(), Mth.clamp(height, SectionPos.SECTION_SIZE, volume.sizeY()), volume.sizeZ(),
				volume.minBlockX(), volume.minBlockY(), volume.minBlockZ());
	}
}
