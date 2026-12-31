// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/**
 * Someone moving through the world, who will need the ground ahead.
 *
 * @param x         position now, in blocks
 * @param velocityX blocks a second
 * @param view      ground needed to each side, in blocks
 * @param later     seconds before any of it can be needed
 */
public record Traveller(double x, double z, double velocityX, double velocityZ, double view, double later) {
	/** Someone who is there already. */
	public Traveller(
			final double x, final double z, final double velocityX, final double velocityZ, final double view) {
		this(x, z, velocityX, velocityZ, view, 0.0);
	}

	double speed() {
		return Math.hypot(velocityX, velocityZ);
	}
}
