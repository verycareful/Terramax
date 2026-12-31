// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.debug;

import java.util.function.DoubleBinaryOperator;

/** Names directions as the game's compass does: north is toward -Z. */
final class Heading {
	/** Clockwise from +X. */
	private static final String[] NAMES = {
			"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};

	/** Blocks to each side at which a distance is compared. */
	private static final double REACH = 4.0;

	private Heading() {
	}

	static String of(final double eastward, final double southward) {
		int eighth = (int) Math.round(Math.atan2(southward, eastward) / (2.0 * Math.PI) * NAMES.length);

		return NAMES[Math.floorMod(eighth, NAMES.length)];
	}

	/**
	 * The way in which a distance shrinks fastest, which is the way to what it is measured to.
	 *
	 * @param distance the distance from a place, given its X and Z
	 */
	static String toward(final DoubleBinaryOperator distance, final double x, final double z) {
		return of(
				distance.applyAsDouble(x - REACH, z) - distance.applyAsDouble(x + REACH, z),
				distance.applyAsDouble(x, z - REACH) - distance.applyAsDouble(x, z + REACH));
	}
}
