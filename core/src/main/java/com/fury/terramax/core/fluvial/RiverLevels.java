// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.GradientNoise2D;
import com.fury.terramax.core.util.Hashing;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

/**
 * Gives the rivers of a tree their water.
 *
 * <p>The water stands under the lowest ground across the river everywhere and never rises on the
 * way down. It lies in level pools of whole blocks, each a few widths long, with a fall between
 * one and the next. Where the ground drops off a cliff the river leaps it in a single fall. A
 * river meets a lake, the sea and a larger river at their level.
 */
final class RiverLevels {
	private static final long SALT_POOL = 0x6A09E667F3BCC909L;
	private static final long SALT_WIDTH = 0x3BB67AE8584CAA73L;

	/** How uneven the width of a river is, over stretches this many widths long. */
	private static final double WIDTH_RANGE = 0.4;
	private static final double WIDTH_STRETCH = 3.5;

	/** Blocks the water stays under its banks. */
	private static final double FREEBOARD = 1.0;

	/** Blocks past the bank where the ground is still looked at. */
	private static final double BANK = 2.0;

	/** Places across the river where the ground is looked at, in half widths: on a small one and on others. */
	private static final double[] ACROSS_SMALL = {-1.0, 0.0, 1.0};
	private static final double[] ACROSS = {-1.0, -0.5, 0.0, 0.5, 1.0};
	private static final double SMALL_HALF = 12.0;

	/** Steepest a river stays where the ground itself does not drop: it cuts down to what it runs into. */
	private static final double STEEPEST = 0.5;

	/** Furthest a river may stand over the larger one it is about to meet. */
	private static final double JOINING_FALL = 3.0;

	/** How far a smaller river may draw down the one it runs into. One that lies lower never reaches it. */
	private static final double DRAWN_DOWN = 6.0;

	/** Steepest that a river leaves a lake, down to where it has cut its bed. */
	private static final double OUTLET_FALL = 0.25;

	/** Blocks of water along a river, near the shore of a lake, below which it only grazes a dent in the land. */
	private static final double GRAZE = 150.0;

	/** Length of a pool in widths, and how unequal pools are. */
	private static final double POOL_WIDTHS = 3.0;
	private static final double SHORTEST_POOL = 0.6;
	private static final double POOL_RANGE = 1.1;
	private static final double LEAST_POOL = 10.0;

	/** Blocks over which the length of pools stays the same. */
	private static final double POOL_CELL = 40.0;

	private final long seed;
	private final HeightField ground;
	private final LakeLevels lakes;
	private final GradientNoise2D uneven;

	RiverLevels(final long seed, final HeightField ground, final LakeLevels lakes) {
		this.seed = seed;
		this.ground = ground;
		this.lakes = lakes;
		this.uneven = new GradientNoise2D(seed ^ SALT_WIDTH);
	}

	/**
	 * Fills in the water of a finished tree.
	 *
	 * @param finished its rivers, each after the one it runs into
	 * @return the same, and those that begin anew at a lake
	 */
	List<RiverStem> fill(final List<RiverStem> finished) {
		List<RiverStem> stems = new ArrayList<>(finished);
		Map<RiverStem, BitSet> joints = new HashMap<>();

		for (RiverStem stem : stems) {
			joints.put(stem, new BitSet());

			if (stem.into != null) {
				joints.get(stem.into).set(stem.joinAt);
			}
		}

		// What each river may stand at, before pools.
		Map<RiverStem, double[]> limits = new ConcurrentHashMap<>();
		Map<RiverStem, double[]> grounds = new ConcurrentHashMap<>();
		stems.parallelStream().forEach(stem -> {
			stem.half = halfWidths(stem);
			grounds.put(stem, IntStream.range(0, stem.points()).parallel()
					.mapToDouble(i -> lowestAcross(stem, i)).toArray());
			limits.put(stem, limits(stem, grounds.get(stem), joints.get(stem)));
		});

		for (int s = 0; s < stems.size(); s++) {
			while (partBeforeClimb(s, stems, limits, grounds)) {
				// What was cut off now stands here, and may have to climb again.
			}
		}

		stems.forEach(stem -> endBelowRest(stem, stems, limits, grounds));

		for (RiverStem stem : stems.reversed()) {
			double[] limit = limits.get(stem);
			settle(stem, limit, grounds.get(stem));

			if (stem.into == null) {
				continue;
			}

			double[] larger = limits.get(stem.into);
			double arriving = limit[limit.length - 1];

			if (arriving < standing(stem.into, larger, stem.joinAt) - DRAWN_DOWN) {
				endInHollow(stem, limit, stems);
			} else if (!stem.into.inLake[stem.joinAt]) {
				larger[stem.joinAt] = Math.min(larger[stem.joinAt], arriving);
			}
		}

		// Some no longer run into another by now.
		stems.forEach(stem -> endBelowRest(stem, stems, limits, grounds));

		for (RiverStem stem : stems) {
			double[] limit = limits.get(stem);
			int last = stem.points() - 1;
			double end;

			if (stem.into == null) {
				end = stem.inLake[last] ? limit[last]
						: Math.max(stem.restLevel, Math.floor(limit[last]));
			} else {
				end = stem.into.level[stem.joinAt];
				limit[last] = Math.min(limit[last], end + JOINING_FALL);
			}

			cutDown(stem, limit, grounds.get(stem));
			stem.level = pools(stem, limit, end);
		}

		return stems;
	}

	/**
	 * Ends a river in a lake that lies lower than the next one on its way, and lets a new one begin
	 * there: a lake that sank to its own sill gives no water to the higher one below it.
	 *
	 * @param s place of the river in the list. The new one takes it, and the old one comes after
	 * @return whether there was such a lake
	 */
	private static boolean partBeforeClimb(
			final int s, final List<RiverStem> stems, final Map<RiverStem, double[]> limits,
			final Map<RiverStem, double[]> grounds) {
		RiverStem stem = stems.get(s);
		double[] limit = limits.get(stem);
		int count = stem.points();
		int last = -1;
		int next = 0;

		while (next < count - 1 && !(stem.inLake[next] && last >= 0 && limit[next] > limit[last])) {
			last = stem.inLake[next] ? next : last;
			next++;
		}

		if (next >= count - 1) {
			return false;
		}

		RiverStem rest = stem.startingAt(next);
		limits.put(rest, Arrays.copyOfRange(limit, next, count));
		grounds.put(rest, Arrays.copyOfRange(grounds.get(stem), next, count));

		for (RiverStem other : stems) {
			if (other.into == stem && other.joinAt >= next) {
				other.into = rest;
				other.joinAt -= next;
			}
		}

		endInLake(stem, last, stems, limits, grounds);
		stems.add(s, rest);

		return true;
	}

	/** Ends a river in its last lake where that lies lower than the place its water was to come to rest. */
	private static void endBelowRest(
			final RiverStem stem, final List<RiverStem> stems, final Map<RiverStem, double[]> limits,
			final Map<RiverStem, double[]> grounds) {
		int last = stem.points() - 1;

		if (stem.into != null || stem.inLake[last]) {
			return;
		}

		while (last >= 0 && !stem.inLake[last]) {
			last--;
		}

		if (last >= 0 && limits.get(stem)[last] < stem.restLevel) {
			endInLake(stem, last, stems, limits, grounds);
		}
	}

	private static void endInLake(
			final RiverStem stem, final int shore, final List<RiverStem> stems,
			final Map<RiverStem, double[]> limits, final Map<RiverStem, double[]> grounds) {
		int end = Math.max(1, lastOnWater(stem, limits.get(stem), shore));
		detach(stem, stems, end);
		stem.endAt(end);
		limits.put(stem, Arrays.copyOf(limits.get(stem), end + 1));
		grounds.put(stem, Arrays.copyOf(grounds.get(stem), end + 1));
	}

	/** How high a river can stand at a point, as low as it has already come down since its spring or a lake. */
	private static double standing(final RiverStem stem, final double[] limit, final int at) {
		double lowest = limit[at];

		for (int i = at; i > 0 && !stem.inLake[i]; i--) {
			lowest = Math.min(lowest, limit[i - 1]);
		}

		return lowest;
	}

	/**
	 * Ends a river at the bottom of a hollow that lies lower than the river it was to join: water
	 * does not climb out again. What was to join it further down seeps away.
	 */
	private static void endInHollow(
			final RiverStem stem, final double[] limit, final List<RiverStem> stems) {
		int bottom = limit.length - 1;

		while (bottom > 1 && limit[bottom - 1] <= limit[bottom]) {
			bottom--;
		}

		boolean lake = stem.inLake[bottom];

		if (lake) {
			while (bottom + 1 < limit.length && stem.inLake[bottom + 1]
					&& limit[bottom + 1] == limit[bottom]) {
				bottom++;
			}

			bottom = lastOnWater(stem, limit, bottom);
		}

		detach(stem, stems, bottom);
		stem.endAt(bottom);

		if (!lake && (!stem.reachesSea || limit[bottom] > stem.restLevel)) {
			stem.seepAway();
		}
	}

	/** The last point of a lake that lies on its open water, going back from one on its shore. */
	private static int lastOnWater(final RiverStem stem, final double[] limit, final int shore) {
		for (int i = shore; i > 0 && stem.inLake[i] && limit[i] == limit[shore]; i--) {
			if (!stem.strait[i]) {
				return i;
			}
		}

		return shore;
	}

	/** Lets rivers seep away that ran into a part of another that is about to go. */
	private static void detach(final RiverStem stem, final List<RiverStem> stems, final int last) {
		for (RiverStem other : stems) {
			if (other.into == stem && other.joinAt > last) {
				other.into = null;
				other.seepAway();
			}
		}
	}

	/** @param joints the points other rivers run into */
	private double[] limits(final RiverStem stem, final double[] lowest, final BitSet joints) {
		int count = stem.points();
		double[] limit = new double[count];
		LakeShore.Water[] lake = new LakeShore.Water[count];
		stem.inLake = new boolean[count];
		stem.strait = new boolean[count];
		stem.floorsMeet = new boolean[count];
		double[] along = RiverStem.lengths(stem.x, stem.z);

		IntStream.range(0, count).parallel().forEach(i -> {
			LakeShore.Water found = lakes.lakeAt(stem.x[i], stem.z[i], stem.basin);
			lake[i] = LakeLevels.levelOf(found) > lowest[i] ? found : null;
			stem.floorsMeet[i] = lake[i] != null && LakeLevels.levelOf(found)
					- ground.heightAt(stem.x[i], stem.z[i]) >= RiverSize.depth(stem.flow[i]);
		});

		for (int i = 0; i < count; i++) {
			if (lake[i] == null) {
				limit[i] = Math.min(lowest[i] - FREEBOARD, stem.bed[i]);
				continue;
			}

			int last = lastIn(lake, i, joints);
			Arrays.fill(stem.inLake, i, last + 1, true);
			Arrays.fill(limit, i, last + 1, LakeLevels.levelOf(lake[i]));
			markStraits(stem.strait, lake, along, i, last);
			i = last;
		}

		return limit;
	}

	/**
	 * The point at which a river leaves the lake it enters at another for good. Where a river
	 * joins it on a neck of land between, or water at another level lies there, that is the last
	 * shore before. Another water at the same level is another lake: the river runs on between the two.
	 */
	private static int lastIn(final LakeShore.Water[] lake, final int enters, final BitSet joints) {
		int shore = enters;

		while (shore + 1 < lake.length && lake[shore + 1] == lake[enters]) {
			shore++;
		}

		int last = shore;

		for (int i = shore + 1; i < lake.length; i++) {
			if (lake[i] == lake[enters]) {
				last = i;
			} else if (joints.get(i) || lake[i] != null && lake[i].level != lake[enters].level) {
				return last;
			}
		}

		return last;
	}

	/**
	 * Finds where a river that has touched a lake still has land to cross before the open water, and
	 * the same on its way out.
	 *
	 * @param lake  the lake at each point
	 * @param along blocks along the river to each point
	 * @param first the first point that touches the lake, and {@code last} the last
	 */
	private static void markStraits(
			final boolean[] strait, final LakeShore.Water[] lake, final double[] along,
			final int first, final int last) {
		int from = pastGrazes(lake, along, first, last, 1);
		int to = pastGrazes(lake, along, last, first, -1);

		for (int i = first; i <= last; i++) {
			strait[i] = i < from || i > to;
		}
	}

	/**
	 * The first point, going one way, of a stretch of water that is more than a graze. Where there is
	 * none, the point to begin with.
	 */
	private static int pastGrazes(
			final LakeShore.Water[] lake, final double[] along, final int start, final int end, final int step) {
		int i = start;

		while (i != end + step) {
			int run = i;

			while (run != end && lake[run + step] == lake[start]) {
				run += step;
			}

			if (Math.abs(along[run] - along[i]) >= GRAZE) {
				return i;
			}

			i = run + step;

			while (i != end + step && lake[i] != lake[start]) {
				i += step;
			}
		}

		return start;
	}

	private double[] halfWidths(final RiverStem stem) {
		double[] half = new double[stem.points()];

		for (int i = 0; i < half.length; i++) {
			double width = RiverSize.width(stem.flow[i]);
			double stretch = width * WIDTH_STRETCH;
			half[i] = width / 2.0
					* (1.0 + WIDTH_RANGE * uneven.sample(stem.x[i] / stretch, stem.z[i] / stretch));
		}

		return half;
	}

	private double lowestAcross(final RiverStem stem, final int i) {
		int before = Math.max(0, i - 1);
		int after = Math.min(stem.points() - 1, i + 1);
		double alongX = stem.x[after] - stem.x[before];
		double alongZ = stem.z[after] - stem.z[before];
		double length = Math.max(1e-9, Math.hypot(alongX, alongZ));
		double half = stem.half[i] + BANK;
		double lowest = Double.MAX_VALUE;

		for (double share : half < SMALL_HALF ? ACROSS_SMALL : ACROSS) {
			lowest = Math.min(lowest, ground.heightAt(
					stem.x[i] - alongZ / length * half * share,
					stem.z[i] + alongX / length * half * share));
		}

		return lowest;
	}

	/** Water never rises on the way down. A lake starts it afresh, and it leaves the lake at a steep run. */
	private static void settle(
			final RiverStem stem, final double[] limit, final double[] lowest) {
		double outlet = Double.NEGATIVE_INFINITY;

		for (int i = 1; i < limit.length; i++) {
			if (stem.inLake[i]) {
				outlet = limit[i];
				continue;
			}

			outlet -= OUTLET_FALL * Math.hypot(stem.x[i] - stem.x[i - 1], stem.z[i] - stem.z[i - 1]);
			limit[i] = Math.min(limit[i - 1],
					Math.max(limit[i], Math.min(lowest[i] - FREEBOARD, outlet)));
		}
	}

	/** Up from the end: the river stands no higher than a steep bed and the drops of the ground allow. */
	private static void cutDown(
			final RiverStem stem, final double[] limit, final double[] lowest) {
		for (int i = stem.points() - 2; i >= 0; i--) {
			if (!stem.inLake[i]) {
				double run = Math.hypot(stem.x[i + 1] - stem.x[i], stem.z[i + 1] - stem.z[i]);
				limit[i] = Math.min(limit[i], Math.max(stem.restLevel, limit[i + 1])
						+ STEEPEST * run + Math.max(0.0, lowest[i] - lowest[i + 1]));
			}
		}
	}

	/** Up from the end: a pool keeps its level until it is long enough and the river can stand higher. */
	private double[] pools(final RiverStem stem, final double[] limit, final double end) {
		double[] along = RiverStem.lengths(stem.x, stem.z);
		double[] level = new double[stem.points()];
		double now = end;
		double from = along[along.length - 1];

		for (int i = level.length - 1; i >= 0; i--) {
			double wanted = stem.inLake[i] ? limit[i] : Math.floor(limit[i]);

			if (wanted > now && (stem.inLake[i] || from - along[i] >= shortest(stem, i))) {
				now = wanted;
				from = along[i];
			}

			level[i] = now;
		}

		return level;
	}

	private double shortest(final RiverStem stem, final int i) {
		double uneven = Hashing.unitDouble(seed, (long) Math.floor(stem.x[i] / POOL_CELL),
				(long) Math.floor(stem.z[i] / POOL_CELL), SALT_POOL);

		return Math.max(LEAST_POOL, POOL_WIDTHS * RiverSize.width(stem.flow[i])
				* (SHORTEST_POOL + POOL_RANGE * uneven));
	}
}
