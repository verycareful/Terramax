// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

/**
 * Single-octave 2D gradient noise, in the Perlin family.
 *
 * <p>Unbounded. There is no permutation table, so no period and no
 * setup cost: lattice gradients come straight from {@link Hashing}. A coordinate
 * ten million blocks out is as cheap and as valid as the origin, which matters
 * because Terramax has no world centre in any meaningful sense.
 *
 * <p>Output is scaled to approximately {@code [-1, 1]}. Gradient noise with unit
 * gradients peaks near {@code +/-0.707} in 2D, so results are multiplied by
 * {@code sqrt(2)}. Extreme values remain rare, as with any gradient noise.
 */
public final class GradientNoise2D {
	/** Compensates for the natural 1/sqrt(2) peak of 2D gradient noise. */
	private static final double NORMALISATION = Math.sqrt(2.0);

	private static final long SALT_GRADIENT = 31L;

	/** Cells remembered along each axis, a power of two. */
	private static final int CELLS_ACROSS = 16;

	private final long seed;

	/**
	 * The cells sampled last, each in the slot its place gives it.
	 *
	 * <p>Working out a gradient costs far more than using it, and samples are nearly always
	 * taken close together. Threads share the slots without a lock: a cell never changes once
	 * made, so the worst a race does is make one twice.
	 */
	private final Cell[] recent = new Cell[CELLS_ACROSS * CELLS_ACROSS];

	/** The gradients at the corners of one lattice cell, named by their step along x, then z. */
	private record Cell(
			long x, long z, double x00, double z00, double x10, double z10,
			double x01, double z01, double x11, double z11) {
	}

	public GradientNoise2D(final long seed) {
		this.seed = seed;
	}

	/** Samples the field. Pure function of seed and position. */
	public double sample(final double x, final double z) {
		long cellX = (long) Math.floor(x);
		long cellZ = (long) Math.floor(z);

		double fracX = x - cellX;
		double fracZ = z - cellZ;

		double weightX = fade(fracX);
		double weightZ = fade(fracZ);

		Cell cell = cellAt(cellX, cellZ);
		double corner00 = cell.x00 * fracX + cell.z00 * fracZ;
		double corner10 = cell.x10 * (fracX - 1.0) + cell.z10 * fracZ;
		double corner01 = cell.x01 * fracX + cell.z01 * (fracZ - 1.0);
		double corner11 = cell.x11 * (fracX - 1.0) + cell.z11 * (fracZ - 1.0);

		double lowerEdge = lerp(corner00, corner10, weightX);
		double upperEdge = lerp(corner01, corner11, weightX);

		return lerp(lowerEdge, upperEdge, weightZ) * NORMALISATION;
	}

	private Cell cellAt(final long x, final long z) {
		int slot = Math.floorMod(z, CELLS_ACROSS) * CELLS_ACROSS + Math.floorMod(x, CELLS_ACROSS);
		Cell cell = recent[slot];

		if (cell == null || cell.x != x || cell.z != z) {
			cell = makeCell(x, z);
			recent[slot] = cell;
		}

		return cell;
	}

	private Cell makeCell(final long x, final long z) {
		double angle00 = angleAt(x, z);
		double angle10 = angleAt(x + 1, z);
		double angle01 = angleAt(x, z + 1);
		double angle11 = angleAt(x + 1, z + 1);

		return new Cell(x, z, Math.cos(angle00), Math.sin(angle00),
				Math.cos(angle10), Math.sin(angle10), Math.cos(angle01), Math.sin(angle01),
				Math.cos(angle11), Math.sin(angle11));
	}

	/**
	 * Direction of the gradient at a lattice corner.
	 *
	 * <p>The gradient is a unit vector at a hashed angle rather than one of the
	 * usual twelve fixed directions. Picking from a small fixed set leaves faint
	 * axis-aligned structure, which is exactly what domain warping is meant to
	 * remove, so it would be self-defeating here.
	 */
	private double angleAt(final long cellX, final long cellZ) {
		return Hashing.unitDouble(seed, cellX, cellZ, SALT_GRADIENT) * Math.TAU;
	}

	/**
	 * Quintic fade, {@code 6t^5 - 15t^4 + 10t^3}.
	 *
	 * <p>Its first and second derivatives are zero at both ends, so cell boundaries
	 * leave no visible creases. The cubic {@code 3t^2 - 2t^3} only zeroes the first
	 * derivative, and the resulting grid shows up once the field drives terrain.
	 */
	private static double fade(final double t) {
		return t * t * t * (t * (t * 6.0 - 15.0) + 10.0);
	}

	private static double lerp(final double a, final double b, final double t) {
		return a + t * (b - a);
	}
}
