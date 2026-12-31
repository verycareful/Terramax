// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.climate.Wind;
import com.fury.terramax.core.climate.WindField;
import com.fury.terramax.core.util.CellMemo;

/** The direction the wind blows, read back between widely spaced nodes: it turns slowly. */
final class PrevailingWind {
	private static final double CELL = 1_024.0;

	private final CellMemo<Wind> nodes;

	PrevailingWind(final WindField wind, final TemperatureField temperature) {
		this.nodes = new CellMemo<>((i, j) ->
				wind.at(i * CELL, j * CELL, temperature.latitude(j * CELL)));
	}

	/** A wind of speed 1, or none where the air stands still. */
	Wind directionAt(final double x, final double z) {
		long i = (long) Math.floor(x / CELL);
		long j = (long) Math.floor(z / CELL);
		double east = x / CELL - i;
		Wind blended = mix(mix(nodes.at(i, j), nodes.at(i + 1, j), east),
				mix(nodes.at(i, j + 1), nodes.at(i + 1, j + 1), east), z / CELL - j);
		double speed = blended.speed();

		return speed == 0.0 ? blended
				: new Wind(blended.eastward() / speed, blended.southward() / speed);
	}

	private static Wind mix(final Wind a, final Wind b, final double t) {
		return new Wind(lerp(a.eastward(), b.eastward(), t), lerp(a.southward(), b.southward(), t));
	}
}
