// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.biome;

import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.CellMemo;

import static com.fury.terramax.core.util.Interpolation.lerp;

/**
 * How much the ground rises and falls around a place.
 *
 * <p>Meant for ground before erosion, which is known everywhere without solving any. Water cuts
 * little into ground that is level to begin with, so it stays nearly as level afterwards.
 */
final class LevelGround {
	/** Blocks between the places the ground is measured at. */
	private static final double CELL = 64.0;

	/** Blocks around a place that count. */
	private static final double REACH = 256.0;

	private static final int DIRECTIONS = 16;

	private final HeightField ground;
	private final CellMemo<Double> measured;

	LevelGround(final HeightField ground) {
		this.ground = ground;
		this.measured = new CellMemo<>((i, j) -> measure(i * CELL, j * CELL));
	}

	/** Blocks from the lowest to the highest ground nearby. */
	double reliefAt(final double x, final double z) {
		long i = (long) Math.floor(x / CELL);
		long j = (long) Math.floor(z / CELL);
		double east = x / CELL - i;

		return lerp(
				lerp(measured.at(i, j), measured.at(i + 1, j), east),
				lerp(measured.at(i, j + 1), measured.at(i + 1, j + 1), east), z / CELL - j);
	}

	/** Every other direction is read at half the reach, so that a narrow rise nearby is not missed. */
	private double measure(final double x, final double z) {
		double lowest = ground.heightAt(x, z);
		double highest = lowest;

		for (int d = 0; d < DIRECTIONS; d++) {
			double angle = 2.0 * Math.PI * d / DIRECTIONS;
			double reach = d % 2 == 0 ? REACH : REACH / 2.0;
			double height = ground.heightAt(x + reach * Math.cos(angle), z + reach * Math.sin(angle));
			lowest = Math.min(lowest, height);
			highest = Math.max(highest, height);
		}

		return highest - lowest;
	}
}
