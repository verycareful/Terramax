// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.climate.LocalClimate;
import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.geology.RockColumn;
import com.fury.terramax.core.geology.RockHistory;
import com.fury.terramax.core.terrain.UpliftHeight;
import com.fury.terramax.core.util.CellMemo;
import java.util.function.DoubleFunction;

/** The rocks of the finished ground, the same ones that shaped it. */
public final class RockField {
	private final RockHistory history;
	private final double cell;
	private final CellMemo<Corner> corners;

	private record Corner(GroundStyle style, double uplift) {
		static Corner mix(final Corner a, final Corner b, final double t) {
			return new Corner(GroundStyle.mix(a.style, b.style, t),
					lerp(a.uplift, b.uplift, t));
		}
	}

	/** @param cell blocks between looked-up places, as in the windows */
	RockField(final RockHistory history, final StyleField styles, final UpliftHeight uplift,
			final double cell) {
		this.history = history;
		this.cell = cell;
		this.corners = new CellMemo<>((i, j) -> new Corner(
				styles.at(i * cell, j * cell), uplift.heightAt(i * cell, j * cell)));
	}

	/** How the ground wears at a place, which includes its climate. */
	GroundStyle styleAt(final double x, final double z) {
		return cornerAt(x, z).style();
	}

	/** The climate that the ground and its cover follow. */
	public LocalClimate climateAt(final double x, final double z) {
		GroundStyle style = styleAt(x, z);

		return new LocalClimate(style.rain(), style.seaTemperature());
	}

	/** The rock at each height of a place, in blocks above the sea. */
	public DoubleFunction<Rock> at(final double x, final double z) {
		Corner here = cornerAt(x, z);
		RockColumn column = history.columnAt(x, z, here.style().events(here.uplift()));

		return height -> column.at(SummitEasing.undo(height));
	}

	private Corner cornerAt(final double x, final double z) {
		long i = (long) Math.floor(x / cell);
		long j = (long) Math.floor(z / cell);
		double east = x / cell - i;

		return Corner.mix(
				Corner.mix(corners.at(i, j), corners.at(i + 1, j), east),
				Corner.mix(corners.at(i, j + 1), corners.at(i + 1, j + 1), east),
				z / cell - j);
	}
}
