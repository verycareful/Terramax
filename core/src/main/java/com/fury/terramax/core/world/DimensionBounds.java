// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

/**
 * The game dimension's vertical extent, and where sea level sits in it.
 *
 * <p>Terrain heights are measured from the sea, so a height of 0 is {@link #SEA_LEVEL} in
 * the game. The mod declares its dimension from these numbers and the simulator draws
 * against them, so the two cannot describe worlds of different heights.
 */
public final class DimensionBounds {
	/** Lowest block. Leaves more than 100 blocks of rock under the deepest trench. */
	public static final int MIN_Y = -256;

	/** One above the highest block. The game allows no dimension to reach higher. */
	public static final int TOP_Y = 2032;

	public static final int HEIGHT = TOP_Y - MIN_Y;

	/**
	 * Game height of the water's surface.
	 *
	 * <p>Vanilla's own sea level, which its ore and structure heights assume.
	 */
	public static final int SEA_LEVEL = 63;

	private DimensionBounds() {
	}
}
