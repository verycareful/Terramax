// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.site;

/**
 * A summit or spur that a castle can hold.
 *
 * @param top      height of the ground there, in blocks above the sea
 * @param rim      blocks to the edge of the high ground in each of {@link #DIRECTIONS} directions.
 *                 Where the ground has no edge, a distance between those beside it
 * @param approach the direction in which the way out is most level
 * @param falling  in how many directions the ground falls away
 * @param drop     how far it falls in those, on average
 * @param room     square blocks inside the edge
 */
public record CastleSite(
		int x, int z, double top, double[] rim, int approach, int falling, double drop, double room) {
	public static final int DIRECTIONS = 16;

	/** Blocks from the middle to the edge, in the direction nearest to a place's own. */
	double edgeTowards(final double atX, final double atZ) {
		double turns = Math.atan2(atZ - z, atX - x) / (2.0 * Math.PI);

		return rim[Math.floorMod((int) Math.round(turns * DIRECTIONS), DIRECTIONS)];
	}

	/** Direction 0 is east and a quarter of them on is south. */
	static double eastOf(final int direction) {
		return Math.cos(2.0 * Math.PI * direction / DIRECTIONS);
	}

	static double southOf(final int direction) {
		return Math.sin(2.0 * Math.PI * direction / DIRECTIONS);
	}
}
