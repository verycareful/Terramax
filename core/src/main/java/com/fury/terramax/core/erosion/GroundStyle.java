// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.geology.RockHistory;

/**
 * How the ground wears at one place.
 *
 * @param range        the landforms here, mixed by their say, then worn by age and rain
 * @param marginRelief   blocks the margins raised. Lines of equal relief run along a range,
 *                       and so do the folds in its rock
 * @param rain           rain falling here
 * @param seaTemperature degrees C this place would have at the height of the sea
 * @param volcanic       share of the ground that volcanoes built, 0 to 1
 * @param hold           slope the ground holds after its age, as a share of what its rock can
 */
record GroundStyle(
		RangeStyle range, double marginRelief, double rain, double seaTemperature,
		double volcanic, double hold) {
	/** Uplift over a range's life, in heights of the range, that squeezes the crust fully. */
	private static final double FULL_SQUEEZE = 4.0;

	/** What happened to the rock here, given the height it was raised to. */
	RockHistory.Events events(final double uplift) {
		return new RockHistory.Events(uplift, marginRelief,
				Math.min(1.0, range.gain() * range.wear() / FULL_SQUEEZE), volcanic);
	}

	static GroundStyle mix(final GroundStyle a, final GroundStyle b, final double t) {
		return new GroundStyle(RangeStyle.mix(a.range, b.range, t),
				lerp(a.marginRelief, b.marginRelief, t),
				lerp(a.rain, b.rain, t), lerp(a.seaTemperature, b.seaTemperature, t),
				lerp(a.volcanic, b.volcanic, t), lerp(a.hold, b.hold, t));
	}
}
