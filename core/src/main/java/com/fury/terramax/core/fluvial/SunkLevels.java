// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;
import java.util.Arrays;

/** Finds how high water can stand in finished ground without any ground having to hold it. */
final class SunkLevels {
	/** Blocks between the points of a river that is laid into the ground. Its water steps down at points only. */
	static final double SPACING = 1.0;

	/** How much wider than planned noise makes a river at most, and the blocks beside it that are looked at too. */
	private static final double RAGGED = 1.35;
	private static final double BESIDE = 1.5;

	/** Blocks between the places looked at across the river. */
	private static final double STEP = 1.0;

	/** Blocks past the end of a piece whose banks its last blocks of water still touch. */
	private static final double PAST_END = 1.0;

	private SunkLevels() {
	}

	/**
	 * Water levels in whole blocks at the points of a refined river, never rising downstream. As elsewhere,
	 * the level at a point is that of the piece which ends there.
	 *
	 * @param highest level at the first point at most
	 * @param rest    level of what the river runs into, which it never lies under
	 */
	static double[] of(
			final RiverStem stem, final HeightField ground, final double highest, final double rest) {
		double[] along = RiverStem.lengths(stem.x, stem.z);
		double[] low = new double[along.length];
		Arrays.setAll(low, i -> lowestAcross(stem, ground, i));
		double[] level = new double[along.length];
		level[0] = Math.max(rest, Math.min(highest, Math.floor(low[0])));

		for (int i = 0; i < level.length - 1; i++) {
			double lowest = Math.min(low[i], low[i + 1]);

			for (int past = i + 2; past < low.length && along[past - 1] - along[i + 1] < PAST_END; past++) {
				lowest = Math.min(lowest, low[past]);
			}

			level[i + 1] = Math.max(rest, Math.min(level[i], Math.floor(lowest)));
		}

		return level;
	}

	/**
	 * The same for a river that runs into another one laid before it.
	 *
	 * <p>The other may step down right where the two meet, so this one may lie as low as the lowest
	 * water beside its end. Once inside the other's banks it has the other's level.
	 */
	static double[] into(
			final RiverStem stem, final HeightField ground, final double highest, final RiverStem other) {
		int last = stem.points() - 1;
		double lowest = Double.POSITIVE_INFINITY;

		for (int i = 0; i < other.points(); i++) {
			if (Math.hypot(other.x[i] - stem.x[last], other.z[i] - stem.z[last])
					< RAGGED * (other.half[i] + stem.half[last]) + BESIDE) {
				lowest = Math.min(lowest, levelFrom(other, i));
			}
		}

		// The end lies on a point of the other, so there always is one.
		double[] level = of(stem, ground, highest, lowest);

		for (int i = last; i > 0; i--) {
			int nearest = nearest(other, stem.x[i], stem.z[i]);

			if (Math.hypot(other.x[nearest] - stem.x[i], other.z[nearest] - stem.z[i]) >= other.half[nearest]) {
				break;
			}

			// Its water reaches as far up the other as it is wide, and the lower of the two would show there.
			int above = nearest;

			while (above > 0 && Math.hypot(other.x[above] - other.x[nearest],
					other.z[above] - other.z[nearest]) < stem.half[i]) {
				above--;
			}

			// Part of it may still lie outside the other's banks, where only its own ground holds it.
			double held = Math.floor(Math.min(lowestAcross(stem, ground, i - 1),
					Math.min(lowestAcross(stem, ground, i), lowestAcross(stem, ground, Math.min(last, i + 1)))));
			level[i] = Math.max(level[i], Math.max(levelFrom(other, nearest),
					Math.min(held, levelFrom(other, above))));
		}

		return level;
	}

	/**
	 * Footing of the pieces of a river laid by this class. Those that lie in the water of the one it runs
	 * into are left out, or they would cut through its falls.
	 *
	 * @param other the river it runs into, laid before it, or null
	 */
	static Footing[] footing(final RiverStem stem, final RiverStem other) {
		Footing[] footing = new Footing[stem.points()];
		Arrays.fill(footing, Footing.SUNK);

		if (other == null) {
			return footing;
		}

		for (int i = footing.length - 1; i > 0; i--) {
			int nearest = nearest(other, stem.x[i], stem.z[i]);

			if (Math.hypot(other.x[nearest] - stem.x[i], other.z[nearest] - stem.z[i]) + stem.half[i]
					>= other.half[nearest]) {
				break;
			}

			footing[i] = null;
		}

		return footing;
	}

	private static int nearest(final RiverStem stem, final double x, final double z) {
		int nearest = 0;

		for (int i = 1; i < stem.points(); i++) {
			if (Math.hypot(stem.x[i] - x, stem.z[i] - z)
					< Math.hypot(stem.x[nearest] - x, stem.z[nearest] - z)) {
				nearest = i;
			}
		}

		return nearest;
	}

	/** Level of the piece that starts at a point. */
	private static double levelFrom(final RiverStem stem, final int point) {
		return stem.level[Math.min(point + 1, stem.points() - 1)];
	}

	/** Lowest ground on a line across the river at a point. */
	private static double lowestAcross(final RiverStem stem, final HeightField ground, final int point) {
		int before = Math.max(0, point - 1);
		int after = Math.min(stem.points() - 1, point + 1);
		double alongX = stem.x[after] - stem.x[before];
		double alongZ = stem.z[after] - stem.z[before];
		double length = Math.max(1e-9, Math.hypot(alongX, alongZ));
		double x = stem.x[point];
		double z = stem.z[point];
		double reach = stem.half[point] * RAGGED + BESIDE;
		double lowest = ground.heightAt(x, z);

		for (double out = STEP; out < reach + STEP; out += STEP) {
			double offX = alongZ / length * Math.min(out, reach);
			double offZ = -alongX / length * Math.min(out, reach);
			lowest = Math.min(lowest, Math.min(
					ground.heightAt(x + offX, z + offZ), ground.heightAt(x - offX, z - offZ)));
		}

		return lowest;
	}
}
