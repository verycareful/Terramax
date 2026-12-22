package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

/**
 * How the ground wears at one place.
 *
 * @param range        the landforms here, mixed by their say, then worn by age and rain
 * @param marginRelief blocks the margins raised. Hard bands follow lines of equal relief,
 *                     which run along a range
 */
record GroundStyle(RangeStyle range, double marginRelief) {
	static GroundStyle mix(final GroundStyle a, final GroundStyle b, final double t) {
		return new GroundStyle(RangeStyle.mix(a.range, b.range, t),
				lerp(a.marginRelief, b.marginRelief, t));
	}
}
