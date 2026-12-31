// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.biome;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.util.CellMemo;

/**
 * Rain averaged over a few kilometres.
 *
 * <p>Behind a range it can fall from wet to dry within a kilometre or two. Biomes told apart by
 * that alone would follow each other in narrow strips.
 */
final class WideRain {
	/** Blocks between the places rain is read at. */
	private static final double CELL = 512.0;

	/** Cells around a place that count, the nearer the more. */
	private static final int REACH = 5;

	/**
	 * Rain added before averaging, so that no rain at all counts for no less than hardly any. The
	 * steps between biomes are multiples of each other, so the average is one of multiples too.
	 */
	private static final double LEAST = 0.0001;

	private final CellMemo<Double> read;
	private final CellMemo<Double> averaged;

	WideRain(final MoistureField rain) {
		this.read = new CellMemo<>((i, j) ->
				Math.log(LEAST + rain.at(i * CELL, j * CELL).precipitation()));
		this.averaged = new CellMemo<>(this::average);
	}

	/** Rain here, measured as {@link com.fury.terramax.core.climate.Moisture#precipitation()} is. */
	double at(final double x, final double z) {
		long i = (long) Math.floor(x / CELL);
		long j = (long) Math.floor(z / CELL);
		double east = x / CELL - i;

		return Math.exp(lerp(
				lerp(averaged.at(i, j), averaged.at(i + 1, j), east),
				lerp(averaged.at(i, j + 1), averaged.at(i + 1, j + 1), east), z / CELL - j)) - LEAST;
	}

	private double average(final long cellX, final long cellZ) {
		double sum = 0.0;
		double weights = 0.0;

		for (int b = -REACH; b <= REACH; b++) {
			for (int a = -REACH; a <= REACH; a++) {
				double weight = 1.0 - Math.hypot(a, b) / REACH;

				if (weight > 0.0) {
					sum += weight * read.at(cellX + a, cellZ + b);
					weights += weight;
				}
			}
		}

		return sum / weights;
	}
}
