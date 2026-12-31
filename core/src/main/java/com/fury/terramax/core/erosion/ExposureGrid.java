// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.climate.Wind;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.IntToDoubleFunction;

/** {@link Exposure} over a window's usable middle, found from its finished ground. */
record ExposureGrid(Lattice waves, Lattice inland, Lattice rise, Lattice lee) {
	/** Distance from the sea that stands for all greater ones. */
	static final double FAR_INLAND = 1_000.0;

	private static final double CELL = 32.0;

	/** Blocks left out at the edge of the solved ground, where nodes have moved off the grid. */
	private static final double EDGE = 64.0;

	/** Open water is looked for in this many directions, up to this many cells away. */
	private static final int DIRECTIONS = 16;
	private static final int WATER_CELLS = 32;

	/** Radius of the ground a place is compared with, in cells. */
	private static final int AROUND_CELLS = 9;

	/** Added to how much the ground varies, so that ripples on a plain do not count as hills. */
	private static final double LEVEL_GROUND = 3.0;

	/** Cells upwind that can give shelter, and the fall of the wind behind what gives it. */
	private static final int SHELTER_CELLS = 12;
	private static final double WIND_FALL = 1.0 / 12.0;

	/** Blocks under the falling wind at which a place is fully sheltered. */
	private static final double FULL_SHELTER = 12.0;

	/**
	 * @param cutOff where the sea does not get in, however low the ground
	 * @param half   half the width of the solved ground
	 */
	static ExposureGrid of(
			final ErosionGrid ground, final CutOff cutOff, final PrevailingWind wind,
			final double centreX, final double centreZ, final double half, final double usable) {
		return new Finder(ground, cutOff, wind, centreX, centreZ, half - EDGE).find(usable);
	}

	Exposure at(final double x, final double z) {
		return new Exposure(waves.at(x, z), inland.at(x, z), rise.at(x, z), lee.at(x, z));
	}

	void writeTo(final DataOutputStream out) throws IOException {
		waves.writeTo(out);
		inland.writeTo(out);
		rise.writeTo(out);
		lee.writeTo(out);
	}

	static ExposureGrid readFrom(final DataInputStream in) throws IOException {
		return new ExposureGrid(Lattice.readFrom(in), Lattice.readFrom(in),
				Lattice.readFrom(in), Lattice.readFrom(in));
	}

	/** Tells places the sea does not get into. */
	interface CutOff {
		boolean at(double x, double z);
	}

	/** The ground on a plain grid, and what is worked out from it. */
	private static final class Finder {
		private final PrevailingWind wind;
		private final CutOff cutOff;
		private final double centreX;
		private final double centreZ;
		private final double originX;
		private final double originZ;
		private final int size;
		private final double[] heights;

		private Finder(final ErosionGrid ground, final CutOff cutOff, final PrevailingWind wind,
				final double centreX, final double centreZ, final double half) {
			this.wind = wind;
			this.cutOff = cutOff;
			this.centreX = centreX;
			this.centreZ = centreZ;
			this.originX = centreX - half;
			this.originZ = centreZ - half;
			this.size = (int) (2.0 * half / CELL) + 1;
			this.heights = forEach(c -> ground.heightAt(x(c), z(c)));
		}

		private ExposureGrid find(final double usable) {
			double[] inland = forEach(c -> isSea(c) ? 0.0 : FAR_INLAND);
			double[] waves = forEach(c -> isSea(c) ? openWater(c) : 0.0);

			// Land takes the waves of the sea nearest to it.
			GridSweep.run(size, CELL, (c, from, blocks) -> {
				if (inland[from] + blocks < inland[c]) {
					inland[c] = inland[from] + blocks;
					waves[c] = waves[from];
				}
			});

			return new ExposureGrid(kept(waves, usable), kept(inland, usable),
					kept(forEach(this::rise), usable), kept(forEach(this::lee), usable));
		}

		private Lattice kept(final double[] values, final double usable) {
			return new Lattice(originX, originZ, CELL, size, values).crop(centreX, centreZ, usable);
		}

		private double[] forEach(final IntToDoubleFunction node) {
			double[] values = new double[size * size];
			Arrays.parallelSetAll(values, node);

			return values;
		}

		private double x(final int c) {
			return originX + c % size * CELL;
		}

		private double z(final int c) {
			return originZ + c / size * CELL;
		}

		/** Rivers graded to the sea lie at its level, not under it. */
		private boolean isSea(final int c) {
			return heights[c] < WindowSolver.SHORE && !cutOff.at(x(c), z(c));
		}

		private boolean inside(final int i, final int j) {
			return i >= 0 && j >= 0 && i < size && j < size;
		}

		/** Share of the water in reach that no land cuts off. Past the grid counts as water. */
		private double openWater(final int c) {
			int open = 0;

			for (int d = 0; d < DIRECTIONS; d++) {
				double angle = 2.0 * Math.PI * d / DIRECTIONS;
				open += openCells(c, Math.cos(angle), Math.sin(angle));
			}

			return open / (double) (DIRECTIONS * WATER_CELLS);
		}

		private int openCells(final int c, final double dx, final double dz) {
			for (int t = 1; t <= WATER_CELLS; t++) {
				int i = (int) Math.round(c % size + dx * t);
				int j = (int) Math.round(c / size + dz * t);

				if (!inside(i, j)) {
					return WATER_CELLS;
				}

				if (!isSea(j * size + i)) {
					return t - 1;
				}
			}

			return WATER_CELLS;
		}

		private double rise(final int c) {
			double sum = 0.0;
			double squares = 0.0;
			int count = 0;

			for (int b = -AROUND_CELLS; b <= AROUND_CELLS; b++) {
				for (int a = -AROUND_CELLS; a <= AROUND_CELLS; a++) {
					int i = c % size + a;
					int j = c / size + b;

					if (a * a + b * b <= AROUND_CELLS * AROUND_CELLS && inside(i, j)) {
						double height = heights[j * size + i];
						sum += height;
						squares += height * height;
						count++;
					}
				}
			}

			double mean = sum / count;
			double spread = Math.sqrt(Math.max(0.0, squares / count - mean * mean));

			return (heights[c] - mean) / (LEVEL_GROUND + spread);
		}

		private double lee(final int c) {
			Wind blows = wind.directionAt(x(c), z(c));
			double under = 0.0;

			for (int t = 1; t <= SHELTER_CELLS; t++) {
				int i = (int) Math.round(c % size - blows.eastward() * t);
				int j = (int) Math.round(c / size - blows.southward() * t);

				if (inside(i, j)) {
					under = Math.max(under,
							heights[j * size + i] - heights[c] - WIND_FALL * CELL * t);
				}
			}

			return Math.min(1.0, under / FULL_SHELTER);
		}
	}
}
