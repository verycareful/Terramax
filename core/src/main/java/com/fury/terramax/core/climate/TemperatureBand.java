// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.climate;

/** How warm a place is over the year, in the steps that biomes are told apart by. */
public enum TemperatureBand {
	ICE_CAP(-12.0),
	POLAR(-4.0),
	COLD(5.0),
	COOL(12.0),
	WARM(20.0),
	HOT(Double.POSITIVE_INFINITY);

	private final double upper;

	TemperatureBand(final double upper) {
		this.upper = upper;
	}

	/** The band of a yearly mean at the ground, in degrees C. */
	public static TemperatureBand of(final double celsius) {
		for (TemperatureBand band : values()) {
			if (celsius < band.upper) {
				return band;
			}
		}

		return HOT;
	}
}
