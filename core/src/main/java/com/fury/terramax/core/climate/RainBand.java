// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.climate;

/**
 * How much rain a place gets, in the steps that biomes are told apart by.
 *
 * <p>Measured as {@link Moisture#precipitation()} is.
 */
public enum RainBand {
	RAINLESS(0.0003),
	/** Ends where rain keeps desert sand from lying. */
	VERY_DRY(0.0015),
	/** Ends about where grass closes over hot ground. */
	DRY(0.004),
	MOIST(0.010),
	WET(Double.POSITIVE_INFINITY);

	private final double upper;

	RainBand(final double upper) {
		this.upper = upper;
	}

	public static RainBand of(final double precipitation) {
		for (RainBand band : values()) {
			if (precipitation < band.upper) {
				return band;
			}
		}

		return WET;
	}
}
