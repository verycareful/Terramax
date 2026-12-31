// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

/** The two blends the terrain is made of. */
public final class Interpolation {
	private Interpolation() {
	}

	/** Straight line from {@code a} at 0 to {@code b} at 1. */
	public static double lerp(final double a, final double b, final double t) {
		return a + (b - a) * t;
	}

	/** 0 at or below 0, 1 at or above 1, and level at both ends. */
	public static double smoothstep(final double x) {
		double t = Math.max(0.0, Math.min(1.0, x));

		return t * t * (3.0 - 2.0 * t);
	}
}
