// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.util.Arrays;
import java.util.function.IntPredicate;

/** The points of a path sorted into squares, to find those near a place. */
final class PointSquares {
	private final double side;

	/** The first point in each slot, and the next after each point. Far squares can share a slot. */
	private final int[] first;
	private final int[] next;
	private final int mask;

	PointSquares(final double[] x, final double[] z, final int count, final double side) {
		this.side = side;
		this.mask = Integer.highestOneBit(Math.max(1, count)) * 4 - 1;
		this.first = new int[mask + 1];
		this.next = new int[count];
		Arrays.fill(first, -1);

		for (int i = count - 1; i >= 0; i--) {
			int slot = slot((long) Math.floor(x[i] / side), (long) Math.floor(z[i] / side));
			next[i] = first[slot];
			first[slot] = i;
		}
	}

	private int slot(final long squareX, final long squareZ) {
		long mixed = squareX * 0x9E3779B97F4A7C15L ^ squareZ * 0xC2B2AE3D27D4EB4FL;

		return (int) (mixed >>> Integer.SIZE) & mask;
	}

	/** The first point of the path that passes a test, of those within reach and some beyond, or -1. */
	int firstNear(final double x, final double z, final double reach, final IntPredicate test) {
		long west = (long) Math.floor((x - reach) / side);
		long east = (long) Math.floor((x + reach) / side);
		long north = (long) Math.floor((z - reach) / side);
		long south = (long) Math.floor((z + reach) / side);
		int found = -1;

		for (long squareZ = north; squareZ <= south; squareZ++) {
			for (long squareX = west; squareX <= east; squareX++) {
				for (int i = first[slot(squareX, squareZ)]; i >= 0 && (found < 0 || i < found); i = next[i]) {
					if (test.test(i)) {
						found = i;
					}
				}
			}
		}

		return found;
	}

	/** The last point within reach. */
	int lastWithin(final double x, final double z, final double reach,
			final double[] pointX, final double[] pointZ) {
		long west = (long) Math.floor((x - reach) / side);
		long east = (long) Math.floor((x + reach) / side);
		long north = (long) Math.floor((z - reach) / side);
		long south = (long) Math.floor((z + reach) / side);
		double reachSquared = reach * reach;
		int found = -1;

		for (long squareZ = north; squareZ <= south; squareZ++) {
			for (long squareX = west; squareX <= east; squareX++) {
				for (int i = first[slot(squareX, squareZ)]; i >= 0; i = next[i]) {
					double dx = pointX[i] - x;
					double dz = pointZ[i] - z;

					if (i > found && dx * dx + dz * dz < reachSquared) {
						found = i;
					}
				}
			}
		}

		return found;
	}
}
