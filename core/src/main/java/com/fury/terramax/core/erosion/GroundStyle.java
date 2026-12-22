package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

/**
 * How the ground wears at one place.
 *
 * @param range        the landforms here, mixed by their say, then worn by age and rain
 * @param marginRelief blocks the margins raised. Hard bands follow lines of equal relief,
 *                     which run along a range
 * @param rain           rain falling here
 * @param seaTemperature degrees C this place would have at the height of the sea
 */
record GroundStyle(
		RangeStyle range, double marginRelief, double rain, double seaTemperature) {
	static GroundStyle mix(final GroundStyle a, final GroundStyle b, final double t) {
		return new GroundStyle(RangeStyle.mix(a.range, b.range, t),
				lerp(a.marginRelief, b.marginRelief, t),
				lerp(a.rain, b.rain, t), lerp(a.seaTemperature, b.seaTemperature, t));
	}
}
