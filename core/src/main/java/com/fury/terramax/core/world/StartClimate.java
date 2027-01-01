// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

/** The climate a player wants to start in, by the yearly mean at sea level in degrees C. */
public enum StartClimate {
	ANY(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY),
	COLD(Double.NEGATIVE_INFINITY, 5.0),
	MODERATE(5.0, 18.0),
	WARM(18.0, Double.POSITIVE_INFINITY);

	private final double lowest;
	private final double upper;

	StartClimate(final double lowest, final double upper) {
		this.lowest = lowest;
		this.upper = upper;
	}

	boolean includes(final double celsius) {
		return celsius >= lowest && celsius < upper;
	}
}
