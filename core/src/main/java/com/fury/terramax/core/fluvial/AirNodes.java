// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.climate.Moisture;
import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SharedTiles;

/**
 * Climate in the middle of each cell of a grid, shared by all areas and lattices that need it.
 *
 * <p>The air is followed to every cell by itself rather than read between wider nodes, so that a
 * river gets the rain of its own side of a range.
 */
final class AirNodes {
	/** Small, so that many threads can follow the air side by side. */
	private static final int TILE_CELLS = 16;

	/** Enough for an area with the widest margins and its neighbours. */
	private static final int TILES_KEPT = 8_000;

	private final SharedTiles<Air> tiles;

	/** @param spacing side of a cell in blocks */
	AirNodes(
			final HeightField uplift, final MoistureField moisture,
			final TemperatureField temperature, final double spacing) {
		this.tiles = new SharedTiles<>(TILE_CELLS, TILES_KEPT, (firstX, firstZ, side) -> {
			Air air = new Air(side, side, 1);

			for (int c = 0; c < side * side; c++) {
				double x = (firstX + c % side + 0.5) * spacing;
				double z = (firstZ + c / side + 0.5) * spacing;
				Moisture here = moisture.solve(x, z);
				air.rain()[c] = Math.max(0.0, here.precipitation());
				air.dryness()[c] = Math.max(0.0, here.saturation() * (1.0 - here.humidity()));
				air.celsius()[c] = temperature.at(x, z, Math.max(0.0, uplift.heightAt(x, z)));
			}

			return air;
		});
	}

	/** Fills in the climate of a rectangle of cells, given one reading for each. */
	void read(final long firstX, final long firstZ, final int width, final int depth, final Air air) {
		tiles.read(firstX, firstZ, width, depth, (tile, from, to) -> {
			air.rain()[to] = tile.rain()[from];
			air.dryness()[to] = tile.dryness()[from];
			air.celsius()[to] = tile.celsius()[from];
		});
	}
}
