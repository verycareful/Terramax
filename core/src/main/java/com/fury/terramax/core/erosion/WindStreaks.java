// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.climate.Wind;
import com.fury.terramax.core.util.FractalNoise2D;

/**
 * Noise averaged along the wind, which draws it out into streaks that follow its turns.
 *
 * @param step  blocks between the places it is averaged over
 * @param steps number of those places to each side
 */
record WindStreaks(FractalNoise2D noise, PrevailingWind wind, double step, int steps) {
	double sample(final double x, final double z) {
		Wind blows = wind.directionAt(x, z);
		double sum = 0.0;

		for (int k = -steps; k <= steps; k++) {
			sum += noise.sample(x + k * step * blows.eastward(),
					z + k * step * blows.southward());
		}

		return sum / (2 * steps + 1);
	}
}
