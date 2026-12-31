// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.SharedTiles;

/** Tiles of the size erosion windows share their lookups in. */
final class WindowTiles {
	/** Blocks along the side of a tile. Every cell size divides it. */
	private static final double TILE_BLOCKS = 1_024.0;

	/** A few more than four neighbouring windows need together. */
	private static final int TILES_KEPT = 1_400;

	private WindowTiles() {
	}

	static <T> SharedTiles<T> of(final double cell, final SharedTiles.Maker<T> maker) {
		return new SharedTiles<>((int) (TILE_BLOCKS / cell), TILES_KEPT, maker);
	}
}
