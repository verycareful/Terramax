// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.util.CellMemo;

/**
 * Heights read off a grid, for those who look at the same wide land over and over.
 *
 * <p>What is narrower than a few nodes is smoothed away. That suits whoever asks which way the
 * land leans, not whoever asks how high it is.
 */
public final class GriddedHeight implements HeightField {
	private static final int TILE_NODES = 32;

	private final double spacing;
	private final CellMemo<float[]> tiles;

	/** @param spacing blocks between nodes */
	public GriddedHeight(final HeightField exact, final double spacing) {
		this.spacing = spacing;
		this.tiles = new CellMemo<>((tileX, tileZ) -> {
			float[] heights = new float[TILE_NODES * TILE_NODES];

			for (int n = 0; n < heights.length; n++) {
				heights[n] = (float) exact.heightAt(
						(tileX * TILE_NODES + n % TILE_NODES) * spacing,
						(tileZ * TILE_NODES + n / TILE_NODES) * spacing);
			}

			return heights;
		});
	}

	@Override
	public double heightAt(final double worldX, final double worldZ) {
		double gridX = worldX / spacing;
		double gridZ = worldZ / spacing;
		long west = (long) Math.floor(gridX);
		long north = (long) Math.floor(gridZ);
		double east = gridX - west;

		return lerp(
				lerp(node(west, north), node(west + 1, north), east),
				lerp(node(west, north + 1), node(west + 1, north + 1), east), gridZ - north);
	}

	private double node(final long x, final long z) {
		float[] tile = tiles.at(Math.floorDiv(x, TILE_NODES), Math.floorDiv(z, TILE_NODES));

		return tile[Math.floorMod(z, TILE_NODES) * TILE_NODES + Math.floorMod(x, TILE_NODES)];
	}
}
