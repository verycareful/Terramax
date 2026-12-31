// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SharedTiles;

/** Ground and climate at the nodes rivers are worked out on, shared by all areas that need them. */
final class LandNodes {
	private static final int TILE_NODES = 64;

	/** Enough for an area with a wide margin and its neighbours. */
	private static final int TILES_KEPT = 2_500;

	private final SharedTiles<double[]> ground;
	private final AirNodes air;
	private final int airCells;

	/**
	 * @param air      the climate of blocks of nodes
	 * @param airCells nodes along the side of such a block
	 */
	LandNodes(
			final HeightField uplift, final AirNodes air, final double spacing, final int airCells) {
		this.air = air;
		this.airCells = airCells;
		this.ground = new SharedTiles<>(TILE_NODES, TILES_KEPT, (firstX, firstZ, side) -> {
			double[] heights = new double[side * side];

			for (int c = 0; c < heights.length; c++) {
				heights[c] = uplift.heightAt(
						(firstX + c % side + 0.5) * spacing, (firstZ + c / side + 0.5) * spacing);
			}

			return heights;
		});
	}

	/**
	 * Reads a rectangle of nodes that begins and ends at whole blocks of climate.
	 *
	 * @param heights takes the ground, row by row
	 */
	Air read(
			final long firstX, final long firstZ, final int width, final int depth,
			final double[] heights) {
		ground.read(firstX, firstZ, width, depth, (tile, from, to) -> heights[to] = tile[from]);

		Air over = new Air(width / airCells, depth / airCells, airCells);
		air.read(Math.floorDiv(firstX, airCells), Math.floorDiv(firstZ, airCells),
				width / airCells, depth / airCells, over);

		return over;
	}
}
