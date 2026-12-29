// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/**
 * Someone moving through the world, who will need the ground ahead.
 *
 * @param x         position now, in blocks
 * @param velocityX blocks a second
 * @param view      ground needed to each side, in blocks
 */
public record Traveller(double x, double z, double velocityX, double velocityZ, double view) {
	double speed() {
		return Math.hypot(velocityX, velocityZ);
	}
}
