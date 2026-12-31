// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.util.Arrays;
import java.util.Collection;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Tells which parts of a river, as planned on the raw uplift, have a say in how the ground wears.
 *
 * <p>A mountain wears far below the uplift. A river held at its planned level there would end up on a
 * dam. So its small upper part is left to {@link StreamSquare}, which finds streams on the finished
 * ground, and where a larger river is steep it only cuts. A small river whose water has come from
 * further than streams are followed stays, as no stream could take its place.
 */
final class RiverReaches {
	/** From this flow on, 13 blocks wide, a river counts as large once it has left the steep. */
	static final double LARGE_FLOW = 0.002;

	/** From this flow on, 22 blocks wide, it always does. */
	private static final double ALWAYS_LARGE_FLOW = 0.01;

	/** Fall per block, over so many blocks ahead, that is steep. */
	private static final double STEEP = 0.1;
	private static final double STEEP_BLOCKS = 250.0;

	/** Least blocks a fall is measured over, near a river's end. */
	private static final double LEAST_BLOCKS = 60.0;

	/** Blocks as the crow flies from which rain still gets into a stream, for one in the middle of its square. */
	private static final double STREAM_REACH = StreamSquare.MARGIN + StreamSquare.SIDE / 2.0;

	/** Share of a river's water from further away than that with which it stays. */
	private static final double FAR_SHARE = 0.5;

	private RiverReaches() {
	}

	/** The footing of the piece that starts at each point of each river of a tree, null where it is a small stream. */
	static Map<RiverStem, Footing[]> of(final Collection<RiverStem> tree) {
		Map<RiverStem, Integer> small = new IdentityHashMap<>();
		tree.forEach(stem -> small.put(stem, smallUntil(stem)));

		// Water that a river brings has to run on in the one it joins, and so on down the tree.
		for (RiverStem stem : tree) {
			RiverStem from = stem;

			while (from.into != null && small.containsKey(from.into) && small.get(from) < from.points() - 1
					&& small.get(from.into) > from.joinAt) {
				small.put(from.into, from.joinAt);
				from = from.into;
			}
		}

		Map<RiverStem, Footing[]> footing = new IdentityHashMap<>();
		tree.forEach(stem -> footing.put(stem, footing(stem, small.get(stem))));

		return footing;
	}

	private static Footing[] footing(final RiverStem stem, final int smallUntil) {
		Footing[] footing = new Footing[stem.points()];
		Arrays.fill(footing, Footing.HOLDS);

		for (int i = smallUntil; i < footing.length; i++) {
			if (!stem.inLake[i] && isSteep(stem, i)) {
				footing[i] = Footing.CUTS;
			}
		}

		Arrays.fill(footing, 0, smallUntil, null);

		return footing;
	}

	/** The first point whose piece is not left out, or the last point. */
	static int first(final Footing[] footing) {
		int first = 0;

		while (first < footing.length - 1 && footing[first] == null) {
			first++;
		}

		return first;
	}

	/**
	 * Where a river begins as a large one, or null if it comes out of a lake there or never does.
	 *
	 * @param fed half the width of the widest large river that has joined it by each point, or 0
	 */
	static RiverHead headOf(final RiverStem stem, final Footing[] footing, final double[] fed) {
		int first = first(footing);

		return first == footing.length - 1 || stem.inLake[first] ? null
				: new RiverHead(stem.x[first], stem.z[first], stem.half[first], fed[Math.min(first + 1, fed.length - 1)]);
	}

	/** The point from which the river stays. A river out of a lake does from there on. */
	private static int smallUntil(final RiverStem stem) {
		int last = stem.points() - 1;
		int i = 0;
		int far = -1;

		while (i < last && !stem.inLake[i] && isSmall(stem, i)) {
			while (Math.hypot(stem.x[far + 1] - stem.x[i], stem.z[far + 1] - stem.z[i]) > STREAM_REACH) {
				far++;
			}

			if (far >= 0 && stem.flow[i] >= StreamSquare.LEAST_FLOW
					&& stem.flow[far] >= FAR_SHARE * stem.flow[i]) {
				break;
			}

			i++;
		}

		return i;
	}

	private static boolean isSmall(final RiverStem stem, final int i) {
		return stem.flow[i] < LARGE_FLOW
				|| stem.flow[i] < ALWAYS_LARGE_FLOW && isSteep(stem, i);
	}

	/** Looks on down the larger river where this one ends, whose water draws its own down. */
	private static boolean isSteep(final RiverStem stem, final int i) {
		RiverStem on = stem;
		int at = i;
		double blocks = 0.0;

		while (blocks < STEEP_BLOCKS) {
			if (at < on.points() - 1) {
				blocks += Math.hypot(on.x[at + 1] - on.x[at], on.z[at + 1] - on.z[at]);
				at++;
			} else if (on.into != null) {
				at = on.joinAt;
				on = on.into;
			} else {
				break;
			}
		}

		return stem.level[i] - on.level[at] >= STEEP * Math.max(LEAST_BLOCKS, blocks);
	}
}
