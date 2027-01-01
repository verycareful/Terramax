// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.util.Hashing;

/**
 * The patches of ground in which caves may open to the sky.
 *
 * <p>Caves come near the surface all over the world. Each square of a wide grid has one round
 * patch, somewhere inside it, and only there may they break through. A patch without a cave
 * under it has no opening.
 */
final class CaveMouths {
	private static final long SALT = 0x3C6EF372FE94F82BL;

	/** Width of a square, in blocks. Sets how far apart openings are. */
	private static final double SPACING = 130.0;

	/** Blocks from the middle of a patch to where caves are shut. */
	private static final double RADIUS = 40.0;

	/** Blocks over which a patch fades out at its rim. */
	private static final double RIM = 12.0;

	private final long seed;

	CaveMouths(final long seed) {
		this.seed = seed ^ SALT;
	}

	/** How freely caves may open here: 1 inside a patch, 0 outside. */
	double openness(final double worldX, final double worldZ) {
		long squareX = (long) Math.floor(worldX / SPACING);
		long squareZ = (long) Math.floor(worldZ / SPACING);
		double awayX = worldX - middle(squareX, squareX, squareZ, 0);
		double awayZ = worldZ - middle(squareZ, squareX, squareZ, 1);

		return Math.clamp((RADIUS - Math.hypot(awayX, awayZ)) / RIM, 0.0, 1.0);
	}

	/** Where the middle of a square's patch lies along one axis. The patch never crosses the square's edge. */
	private double middle(final long square, final long squareX, final long squareZ, final long axis) {
		double within = Hashing.unitDouble(seed, squareX, squareZ, axis);

		return square * SPACING + RADIUS + within * (SPACING - 2.0 * RADIUS);
	}
}
