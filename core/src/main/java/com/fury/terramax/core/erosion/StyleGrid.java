// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.SharedTiles;

/** Ground styles on a plain grid, which need only be finer than they change. */
final class StyleGrid {

	/** Blocks past the solved square, so a node moved off its cell still has four nodes round it. */
	private static final double BORDER = 128.0;

	private final double cell;
	private final double originX;
	private final double originZ;
	private final int size;
	private final GroundStyle[] styles;

	StyleGrid(final SharedTiles<GroundStyle[]> shared, final double cell,
			final double centreX, final double centreZ, final double half) {
		this.cell = cell;
		this.size = (int) (2.0 * (half + BORDER) / cell) + 1;
		this.originX = centreX - half - BORDER;
		this.originZ = centreZ - half - BORDER;
		this.styles = new GroundStyle[size * size];

		shared.read(Math.round(originX / cell), Math.round(originZ / cell), size,
				(tile, from, to) -> styles[to] = tile[from]);
	}

	static SharedTiles<GroundStyle[]> tiles(final StyleField field, final double cell) {
		return WindowTiles.of(cell, (firstX, firstZ, side) -> {
			GroundStyle[] tile = new GroundStyle[side * side];

			for (int c = 0; c < tile.length; c++) {
				tile[c] = field.at((firstX + c % side) * cell, (firstZ + c / side) * cell);
			}

			return tile;
		});
	}

	GroundStyle at(final double x, final double z) {
		double a = (x - originX) / cell;
		double b = (z - originZ) / cell;
		int i = (int) a;
		int j = (int) b;
		int c = j * size + i;

		return GroundStyle.mix(
				GroundStyle.mix(styles[c], styles[c + 1], a - i),
				GroundStyle.mix(styles[c + size], styles[c + size + 1], a - i), b - j);
	}
}
