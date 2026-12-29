// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;

/** Finds how high water can stand in finished ground without any ground having to hold it. */
final class SunkLevels {
	/** How much wider than planned noise makes a river at most, and the blocks beside it that are looked at too. */
	private static final double RAGGED = 1.35;
	private static final double BESIDE = 1.5;

	/** Blocks between the places looked at across the river. */
	private static final double STEP = 1.0;

	/** Blocks past the end of a piece whose banks its last blocks of water still touch. */
	private static final double PAST_END = 1.5;

	private SunkLevels() {
	}

	/**
	 * Water levels in whole blocks at the points of a river, never rising downstream. As elsewhere,
	 * the level at a point is that of the piece which ends there.
	 *
	 * @param highest level at the first point at most
	 * @param rest    level of what the river runs into, which it never lies under
	 */
	static double[] of(
			final RiverStem stem, final HeightField ground, final double highest, final double rest) {
		double[] level = new double[stem.points()];
		double before = Math.min(highest, Math.floor(lowestAcross(stem, ground, 0, 0.0)));
		level[0] = Math.max(rest, before);

		for (int i = 0; i < level.length - 1; i++) {
			double length = Math.max(PAST_END, Math.hypot(stem.x[i + 1] - stem.x[i], stem.z[i + 1] - stem.z[i]));
			double low = Double.POSITIVE_INFINITY;

			for (double share : new double[] {0.0, 0.5, 1.0, 1.0 + PAST_END / length}) {
				low = Math.min(low, lowestAcross(stem, ground, i, share));
			}

			level[i + 1] = Math.max(rest, Math.min(level[i], Math.floor(low)));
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

			level[i] = Math.max(level[i], levelFrom(other, nearest));
		}

		return level;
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

	/** Lowest ground on a line across the piece that starts at a point, at a share of its length. */
	private static double lowestAcross(
			final RiverStem stem, final HeightField ground, final int piece, final double share) {
		int next = Math.min(piece + 1, stem.points() - 1);
		int from = Math.min(piece, next - 1);
		double alongX = stem.x[next] - stem.x[from];
		double alongZ = stem.z[next] - stem.z[from];
		double length = Math.max(1e-9, Math.hypot(alongX, alongZ));
		double x = stem.x[from] + alongX * share;
		double z = stem.z[from] + alongZ * share;
		double reach = Math.max(stem.half[from], stem.half[next]) * RAGGED + BESIDE;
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
