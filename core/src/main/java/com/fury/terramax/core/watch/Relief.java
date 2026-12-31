// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.watch;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.terrain.HeightField;
import java.util.stream.IntStream;

/**
 * A copy of the heights of a square of land, taken at one moment.
 *
 * @param west    x of the first node
 * @param north   z of the first node
 * @param cell    blocks between nodes
 * @param side    nodes along each side
 * @param heights row by row, in blocks above the sea
 */
public record Relief(double west, double north, double cell, int side, float[] heights) {
	/** Copies the square around a centre, on all cores of the pool it is called in. */
	public static Relief of(
			final HeightField ground, final double centreX, final double centreZ,
			final double half, final double cell) {
		int side = (int) Math.round(2.0 * half / cell) + 1;
		double west = centreX - half;
		double north = centreZ - half;
		float[] heights = new float[side * side];
		IntStream.range(0, side).parallel().forEach(j -> {
			for (int i = 0; i < side; i++) {
				heights[j * side + i] = (float) ground.heightAt(west + i * cell, north + j * cell);
			}
		});

		return new Relief(west, north, cell, side, heights);
	}

	/** The same land without its narrow shapes: each round averages a node with those beside it. */
	public Relief softened(final int rounds) {
		float[] now = heights.clone();

		for (int round = 0; round < rounds; round++) {
			now = averaged(averaged(now, 1, side), side, 1);
		}

		return new Relief(west, north, cell, side, now);
	}

	/**
	 * @param step from a node to the next along the lines averaged
	 * @param line from a line to the next
	 */
	private float[] averaged(final float[] from, final int step, final int line) {
		float[] to = new float[from.length];

		for (int j = 0; j < side; j++) {
			for (int i = 0; i < side; i++) {
				int c = j * line + i * step;
				to[c] = (from[i > 0 ? c - step : c] + 2.0F * from[c] + from[i < side - 1 ? c + step : c]) / 4.0F;
			}
		}

		return to;
	}

	/** The height between the nodes around a place. Past the edge, that of the edge. */
	public double at(final double x, final double z) {
		double a = Math.clamp((x - west) / cell, 0.0, side - 1.0);
		double b = Math.clamp((z - north) / cell, 0.0, side - 1.0);
		int i = Math.min((int) a, side - 2);
		int j = Math.min((int) b, side - 2);
		int c = j * side + i;

		return lerp(lerp(heights[c], heights[c + 1], a - i),
				lerp(heights[c + side], heights[c + side + 1], a - i), b - j);
	}

	/** The same without creases at the nodes, for nodes far apart. */
	public double smoothAt(final double x, final double z) {
		double a = Math.clamp((x - west) / cell, 0.0, side - 1.0);
		double b = Math.clamp((z - north) / cell, 0.0, side - 1.0);
		int i = Math.min((int) a, side - 2);
		int j = Math.min((int) b, side - 2);
		double[] rows = new double[4];

		for (int k = 0; k < rows.length; k++) {
			int row = Math.clamp(j + k - 1, 0, side - 1) * side;
			rows[k] = through(heights[row + Math.max(0, i - 1)], heights[row + i], heights[row + i + 1],
					heights[row + Math.min(side - 1, i + 2)], a - i);
		}

		return through(rows[0], rows[1], rows[2], rows[3], b - j);
	}

	/** A Catmull-Rom curve through the middle two of four values. */
	private static double through(
			final double before, final double from, final double to, final double after, final double t) {
		return from + 0.5 * t * (to - before
				+ t * (2.0 * before - 5.0 * from + 4.0 * to - after
						+ t * (3.0 * (from - to) + after - before)));
	}
}
