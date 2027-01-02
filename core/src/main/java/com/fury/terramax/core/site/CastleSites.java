// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.site;

import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.world.TerramaxWorld;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/** Finds spurs and crags: level on top, falling away steeply on most sides, reached from one. */
public final class CastleSites {
	/** Blocks between the places looked at, which are the same wherever a search begins. */
	private static final int STEP = 4;

	/**
	 * Level ground stays within so many blocks of the middle's height at both distances, on so many
	 * sides. The approach may rise, since a spur leaves its mountain that way.
	 */
	private static final double[] LEVEL_AT = {16.0, 24.0};
	private static final double LEVEL_WITHIN = 14.0;
	private static final int LEVEL_SIDES = 12;

	/** How far the ground inside the edge may rise over the middle. Beyond that it is a mountainside. */
	private static final double HIGHEST_INSIDE = 12.0;

	/** Square blocks that a keep, a court and the wall around them need. */
	private static final double LEAST_ROOM = 900.0;

	/** Blocks from the middle between which the edge has to lie. */
	private static final int NEAREST_RIM = 10;
	private static final int FURTHEST_RIM = 60;

	/** The edge is where the ground falls more than this a block over this many blocks. */
	private static final double RIM_FALL = 0.8;
	private static final int RIM_RUN = 12;

	/** A side falls away if it drops this far within so many blocks past its edge. */
	private static final double DEEP_DROP = 25.0;
	private static final int DROP_RUN = 40;
	private static final int FALLING_SIDES = 9;

	/** How much further out an edge may lie than both beside it: a wall cannot go around a sharp crest. */
	private static final double LONGEST_SPIKE = 1.5;

	/** Blocks between two sites, so that one mountain does not fill the list. */
	private static final double APART = 300.0;

	private static final int NO_RIM = -1;

	private final TerrainHeight terrain;

	private CastleSites(final TerrainHeight terrain) {
		this.terrain = terrain;
	}

	/** Every site of a square, best first. Solves the ground it needs, which takes minutes. */
	public static List<CastleSite> near(final TerramaxWorld world, final int x, final int z, final int radius) {
		world.terrain().solveAround(x, z, radius + FURTHEST_RIM + DROP_RUN);

		return new CastleSites(world.terrain()).within(x, z, radius);
	}

	private List<CastleSite> within(final int x, final int z, final int radius) {
		List<CastleSite> found = new ArrayList<>();

		for (int atX = Math.ceilDiv(x - radius, STEP) * STEP; atX <= x + radius; atX += STEP) {
			for (int atZ = Math.ceilDiv(z - radius, STEP) * STEP; atZ <= z + radius; atZ += STEP) {
				double top = terrain.heightAt(atX, atZ);

				if (top > 0.0 && isLevel(atX, atZ, top)) {
					at(atX, atZ, top).ifPresent(found::add);
				}
			}
		}

		found.sort(Comparator.comparingDouble((CastleSite site) -> site.falling() * Math.sqrt(site.room())).reversed());

		return spread(found);
	}

	private boolean isLevel(final int x, final int z, final double top) {
		int level = 0;

		for (int d = 0; d < CastleSite.DIRECTIONS; d++) {
			boolean flat = true;

			for (double distance : LEVEL_AT) {
				flat &= Math.abs(heightOut(x, z, d, distance) - top) <= LEVEL_WITHIN;
			}

			if (flat) {
				level++;
			}
		}

		return level >= LEVEL_SIDES;
	}

	/** Keeps the best of each group of sites that lie close together. */
	private static List<CastleSite> spread(final List<CastleSite> best) {
		List<CastleSite> kept = new ArrayList<>();

		for (CastleSite site : best) {
			if (kept.stream().allMatch(other ->
					Math.hypot(other.x() - site.x(), other.z() - site.z()) >= APART)) {
				kept.add(site);
			}
		}

		return kept;
	}

	private Optional<CastleSite> at(final int x, final int z, final double top) {
		if (terrain.snowSettlesAt(x, z, top)) {
			return Optional.empty();
		}

		double[] rim = new double[CastleSite.DIRECTIONS];
		int approach = NO_RIM;
		double gentlest = Double.POSITIVE_INFINITY;
		int falling = 0;
		double drops = 0.0;

		for (int d = 0; d < rim.length; d++) {
			rim[d] = rimTowards(x, z, d);
			double drop = dropPast(x, z, d, rim[d] == NO_RIM ? NEAREST_RIM : rim[d]);

			if (rim[d] != NO_RIM && drop >= DEEP_DROP) {
				falling++;
				drops += drop;
			} else if (slopeOut(x, z, d) < gentlest) {
				gentlest = slopeOut(x, z, d);
				approach = d;
			}
		}

		if (falling < FALLING_SIDES || approach == NO_RIM) {
			return Optional.empty();
		}

		double[] edge = withoutSpikes(closed(rim));
		double room = roomIn(edge);

		return room < LEAST_ROOM || isOverlooked(x, z, top, edge) ? Optional.empty()
				: Optional.of(new CastleSite(x, z, top, edge, approach, falling, drops / falling, room));
	}

	private boolean isOverlooked(final int x, final int z, final double top, final double[] edge) {
		for (int d = 0; d < edge.length; d++) {
			for (int r = STEP; r <= edge[d]; r += STEP) {
				if (heightOut(x, z, d, r) - top > HIGHEST_INSIDE) {
					return true;
				}
			}
		}

		return false;
	}

	private static double[] withoutSpikes(final double[] rim) {
		double[] shortened = new double[rim.length];

		for (int d = 0; d < rim.length; d++) {
			double beside = Math.max(rim[Math.floorMod(d - 1, rim.length)], rim[(d + 1) % rim.length]);
			shortened[d] = Math.min(rim[d], LONGEST_SPIKE * beside);
		}

		return shortened;
	}

	private static double roomIn(final double[] rim) {
		double room = 0.0;

		for (int d = 0; d < rim.length; d++) {
			room += rim[d] * rim[(d + 1) % rim.length] * Math.sin(2.0 * Math.PI / rim.length) / 2.0;
		}

		return room;
	}

	private double rimTowards(final int x, final int z, final int direction) {
		for (int r = NEAREST_RIM; r <= FURTHEST_RIM; r++) {
			if (heightOut(x, z, direction, r) - heightOut(x, z, direction, r + RIM_RUN) > RIM_FALL * RIM_RUN) {
				return r;
			}
		}

		return NO_RIM;
	}

	/** How far the ground falls below its height at a distance, within a short way further out. */
	private double dropPast(final int x, final int z, final int direction, final double from) {
		double lowest = Double.POSITIVE_INFINITY;

		for (int r = 1; r <= DROP_RUN; r++) {
			lowest = Math.min(lowest, heightOut(x, z, direction, from + r));
		}

		return heightOut(x, z, direction, from) - lowest;
	}

	/** How far the ground rises or falls on the way out, past where an edge can lie. */
	private double slopeOut(final int x, final int z, final int direction) {
		return Math.abs(heightOut(x, z, direction, FURTHEST_RIM + DROP_RUN)
				- heightOut(x, z, direction, NEAREST_RIM));
	}

	private double heightOut(final int x, final int z, final int direction, final double distance) {
		return terrain.heightAt(
				x + distance * CastleSite.eastOf(direction), z + distance * CastleSite.southOf(direction));
	}

	/** Gives each side without an edge a distance between the edges to its left and right. */
	private static double[] closed(final double[] rim) {
		double[] closed = new double[rim.length];

		for (int d = 0; d < rim.length; d++) {
			int before = 0;
			int after = 0;

			while (rim[Math.floorMod(d - before, rim.length)] == NO_RIM) {
				before++;
			}

			while (rim[Math.floorMod(d + after, rim.length)] == NO_RIM) {
				after++;
			}

			double left = rim[Math.floorMod(d - before, rim.length)];
			double right = rim[Math.floorMod(d + after, rim.length)];
			closed[d] = before == 0 ? left : left + (right - left) * before / (before + after);
		}

		return closed;
	}
}
