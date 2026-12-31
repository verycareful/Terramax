// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** The hollows of a flooded lattice, and where water settles in them. */
final class Hollows {
	/**
	 * Bisection steps when solving a water level.
	 *
	 * <p>Twenty-four halvings resolve a 1,000-block depression to well under a block,
	 * which is finer than the terrain can express, so the answer is exact for every
	 * purpose the world has.
	 */
	private static final int BISECTION_STEPS = 24;

	private Hollows() {
	}

	/**
	 * The cells of each hollow, in the order of the lattice, so that sums over a hollow come out
	 * the same in every lattice that holds it.
	 *
	 * <p>Depressions come out of the flood already grouped: priority-flood raises every
	 * cell to the level of the lowest rim it sits behind, so one connected run of cells
	 * sharing a filled elevation is one depression, and that elevation is its spill
	 * point. Nothing has to be searched for.
	 */
	static List<int[]> of(final FlowLattice flow) {
		return of(flow, IntStream.range(0, flow.size()).toArray());
	}

	/** The hollows made up of these cells. No hollow may have only a part of its cells among them. */
	static List<int[]> of(final FlowLattice flow, final int[] cells) {
		boolean[] known = new boolean[flow.size()];
		int[] stack = new int[cells.length];
		int[] group = new int[cells.length];
		List<int[]> hollows = new ArrayList<>();

		for (int start : cells) {
			if (known[start] || !flow.submerged(start)) {
				continue;
			}

			double spill = flow.filled(start);
			int count = 0;
			int top = 0;
			stack[top++] = start;
			known[start] = true;

			while (top > 0) {
				int i = stack[--top];
				group[count++] = i;

				int ix = flow.cellX(i);
				int iz = flow.cellZ(i);

				for (int nz = Math.max(0, iz - 1); nz <= Math.min(flow.depth() - 1, iz + 1); nz++) {
					for (int nx = Math.max(0, ix - 1); nx <= Math.min(flow.width() - 1, ix + 1); nx++) {
						int j = flow.index(nx, nz);

						if (!known[j] && flow.submerged(j) && flow.filled(j) == spill) {
							known[j] = true;
							stack[top++] = j;
						}
					}
				}
			}

			int[] hollow = Arrays.copyOf(group, count);
			Arrays.sort(hollow);
			hollows.add(hollow);
		}

		return hollows;
	}

	/**
	 * Where the water of a hollow settles when it cannot fill it: where as much is lost from its
	 * surface as flows in.
	 *
	 * <p>Area grows with level, so loss grows with level while inflow does not. There is
	 * therefore exactly one crossing and bisection finds it.
	 *
	 * @param ground heights of its cells, lowest first
	 * @param loss   lost from each cell under water
	 * @param rim    a level at which more is lost than flows in
	 */
	static double balance(
			final double[] ground, final double loss, final double inflow, final double rim) {
		double low = ground[0];
		double high = rim;

		for (int step = 0; step < BISECTION_STEPS; step++) {
			double mid = (low + high) * 0.5;

			if (loss * countBelow(ground, mid) < inflow) {
				low = mid;
			} else {
				high = mid;
			}
		}

		return (low + high) * 0.5;
	}

	/** How many of the cells have their ground below a candidate water level. */
	static int countBelow(final double[] ground, final double level) {
		int low = 0;
		int high = ground.length;

		while (low < high) {
			int mid = (low + high) >>> 1;

			if (ground[mid] < level) {
				low = mid + 1;
			} else {
				high = mid;
			}
		}

		return low;
	}
}
