// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.Hashing;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Heights on a square grid whose nodes are moved off their places at random.
 *
 * <p>On a plain grid water can only run in eight directions, and the valleys show it. A
 * node's move depends on its place in the world alone, so two windows covering the same
 * ground use the same nodes.
 */
abstract class JitteredNodes {
	/** Furthest a node moves along each axis, in cells. */
	private static final double JITTER = 0.35;

	/** Keeps grids of different cell sizes from sharing their moves. */
	private static final long CELL_SALT = 7_919L;

	/** Distance, in cells, at which a node stops counting toward a height read back. */
	private static final double FIT_RADIUS = 1.65;

	private static final int FIT_NODES = 4;

	/** Holds the fitted plane level where the nodes leave its tilt undecided. */
	private static final double FIT_DAMPING = 1e-3;

	final double cell;
	final int size;
	final long firstX;
	final long firstZ;
	private final long jitterSeed;

	JitteredNodes(
			final long seed, final double cell, final int size, final long firstX, final long firstZ) {
		this.cell = cell;
		this.size = size;
		this.firstX = firstX;
		this.firstZ = firstZ;
		this.jitterSeed = (long) cell * CELL_SALT + seed;
	}

	/** Writes the constructor's arguments in their order, except the seed. */
	final void writePlace(final DataOutputStream out) throws IOException {
		out.writeDouble(cell);
		out.writeInt(size);
		out.writeLong(firstX);
		out.writeLong(firstZ);
	}

	abstract double nodeX(int i, int j);

	abstract double nodeZ(int i, int j);

	abstract double height(int i, int j);

	final double placeX(final int i, final int j) {
		return (firstX + i + jitter(jitterSeed, firstX + i, firstZ + j)) * cell;
	}

	final double placeZ(final int i, final int j) {
		return (firstZ + j + jitter(jitterSeed + 1, firstX + i, firstZ + j)) * cell;
	}

	private static double jitter(final long seed, final long x, final long z) {
		return (Hashing.unitDouble(seed, x, z, 0) - 0.5) * 2.0 * JITTER;
	}

	/** Height of a plane fitted to the 16 nodes around a point, the near ones counting most. */
	final double heightAt(final double x, final double z) {
		int fromI = (int) Math.floor(x / cell - firstX) - 1;
		int fromJ = (int) Math.floor(z / cell - firstZ) - 1;
		int toI = Math.min(size, fromI + FIT_NODES);
		int toJ = Math.min(size, fromJ + FIT_NODES);
		double s = 0.0, sx = 0.0, sz = 0.0, sxx = 0.0, sxz = 0.0, szz = 0.0;
		double sh = 0.0, sxh = 0.0, szh = 0.0;

		for (int j = Math.max(0, fromJ); j < toJ; j++) {
			for (int i = Math.max(0, fromI); i < toI; i++) {
				double a = (nodeX(i, j) - x) / cell;
				double b = (nodeZ(i, j) - z) / cell;
				double near = 1.0 - (a * a + b * b) / (FIT_RADIUS * FIT_RADIUS);

				if (near <= 0.0) {
					continue;
				}

				double k = near * near * near;
				double h = height(i, j);
				s += k;
				sx += k * a;
				sz += k * b;
				sxx += k * a * a;
				sxz += k * a * b;
				szz += k * b * b;
				sh += k * h;
				sxh += k * a * h;
				szh += k * b * h;
			}
		}

		// Weighted least squares by Cramer's rule, solved for the plane's height at the point.
		double damping = FIT_DAMPING * s;
		sxx += damping;
		szz += damping;
		double p = sxx * szz - sxz * sxz;
		double q = sx * szz - sz * sxz;
		double r = sx * sxz - sz * sxx;

		return (sh * p - sxh * q + szh * r) / (s * p - sx * q + sz * r);
	}
}
