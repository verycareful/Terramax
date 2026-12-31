// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.util.Hashing;
import java.util.Arrays;
import java.util.PriorityQueue;

/**
 * Follows the rain down a square of finished ground, node by node.
 *
 * <p>Water leaves a node toward the true direction of its slope, not the nearest of eight: it takes
 * one of the two neighbours around that direction, more often the closer one (after Fairfield and
 * Leymarie 1991). With the nearest alone, even slopes fill with dead straight, parallel streams.
 */
final class RainRouting {
	private static final long SALT_WAY = 0x71374491428A2F98L;

	/** The neighbours in a circle, so that each two in a row span an eighth of it. */
	private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
	private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};
	private static final double EIGHTH = Math.PI / 4.0;

	/** Steps that heights are told apart by while the ground is flooded, so that level ground drains too. */
	private static final double STEPS_PER_BLOCK = 1_024.0;

	/** Added to the steps so that they stay positive under the sea. */
	private static final long LOWEST_STEP = 1L << 22;

	private final int size;
	private final long firstX;
	private final long firstZ;
	private final long seed;

	/** Heights with every pit filled up to its lowest rim. */
	private final double[] filled;

	/** Where each node drains to, or -1 where its water leaves the ground. */
	final int[] downstream;

	/** All nodes, each after the one it drains to. */
	final int[] upward;

	/**
	 * @param firstX number of the first node in the world, along x
	 * @param ground height of each node
	 * @param ends   nodes where water leaves the ground. Those on the edge of the square always do
	 */
	RainRouting(
			final long seed, final long firstX, final long firstZ, final int size,
			final double[] ground, final boolean[] ends) {
		this.seed = seed;
		this.firstX = firstX;
		this.firstZ = firstZ;
		this.size = size;
		this.filled = new double[ground.length];
		this.downstream = new int[ground.length];
		this.upward = new int[ground.length];
		flood(ground, ends);

		for (int c = 0; c < downstream.length; c++) {
			if (downstream[c] >= 0) {
				downstream[c] = wayDown(c, downstream[c]);
			}
		}
	}

	/** Fills pits from the ends inland. Each node first drains to where the flood came from. */
	private void flood(final double[] ground, final boolean[] ends) {
		PriorityQueue<Long> next = new PriorityQueue<>();
		boolean[] seen = new boolean[ground.length];
		Arrays.fill(downstream, -1);

		for (int c = 0; c < ground.length; c++) {
			if (ends[c] || isEdge(c)) {
				seen[c] = true;
				next.add(entry(steps(ground[c]), c));
			}
		}

		int done = 0;

		while (!next.isEmpty()) {
			long entry = next.remove();
			long steps = entry >>> Integer.SIZE;
			int c = (int) entry;
			filled[c] = steps / STEPS_PER_BLOCK;
			upward[done++] = c;

			for (int k = 0; k < DX.length; k++) {
				int x = c % size + DX[k];
				int z = c / size + DZ[k];
				int near = z * size + x;

				if (x >= 0 && z >= 0 && x < size && z < size && !seen[near]) {
					seen[near] = true;
					downstream[near] = c;
					next.add(entry(Math.max(steps(ground[near]), steps + 1), near));
				}
			}
		}
	}

	private static long steps(final double height) {
		return (long) (height * STEPS_PER_BLOCK) + LOWEST_STEP;
	}

	private static long entry(final long steps, final int node) {
		return steps << Integer.SIZE | node;
	}

	boolean isEdge(final int c) {
		int x = c % size;
		int z = c / size;

		return x == 0 || z == 0 || x == size - 1 || z == size - 1;
	}

	/** The neighbour the water of a node takes, always a lower one. */
	private int wayDown(final int c, final int otherwise) {
		double steepest = 0.0;
		int way = otherwise;

		for (int k = 0; k < DX.length; k++) {
			int straight = neighbour(c, k % 2 == 0 ? k : (k + 1) % DX.length);
			int slanted = neighbour(c, k % 2 == 0 ? k + 1 : k);
			double ahead = filled[c] - filled[straight];
			double aside = filled[straight] - filled[slanted];
			double angle = Math.clamp(Math.atan2(aside, ahead), 0.0, EIGHTH);
			double slope = ahead * Math.cos(angle) + aside * Math.sin(angle);

			if (slope <= steepest) {
				continue;
			}

			boolean slants = Hashing.unitDouble(
					seed, firstX + c % size, firstZ + c / size, SALT_WAY) < angle / EIGHTH;
			int first = slants ? slanted : straight;
			int second = slants ? straight : slanted;

			if (filled[first] < filled[c] || filled[second] < filled[c]) {
				steepest = slope;
				way = filled[first] < filled[c] ? first : second;
			}
		}

		return way;
	}

	private int neighbour(final int c, final int k) {
		return c + DZ[k] * size + DX[k];
	}

	/** Adds up what falls on each node and all that drains to it. */
	double[] gather(final double[] rain) {
		double[] water = rain.clone();

		for (int i = upward.length - 1; i >= 0; i--) {
			int c = upward[i];

			if (downstream[c] >= 0) {
				water[downstream[c]] += water[c];
			}
		}

		return water;
	}
}
