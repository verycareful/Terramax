// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.util.FractalNoise2D;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * The lakes around a window, and the ground that holds them.
 *
 * <p>Drainage finds lakes on a lattice and gives each a reach a little past its shore, inside
 * which any ground under its level is water. Real ground dips between the nodes, so at the
 * end of the reach it can lie under the level, and the water would stand there as a wall. In
 * such a gap the ground is raised to a rim, with a bank falling away on both sides. How wide the
 * rim is varies from place to place, or it would run as straight as the lattice does.
 *
 * <p>The same rim keeps the sea out of closed basins below it. The floors of closed basins, which
 * sediment has levelled, are held here as well, under water or dry.
 */
final class LakeGrid {
	/** Blocks the rim stands above the water. Reading the grid back rounds a crest off. */
	private static final double RIM = 3.0;

	/** Blocks over the water from which land holds it by itself. A rim on such land would show the lattice. */
	private static final double LEAST_SHORE = 0.25;

	/**
	 * Blocks over the water that land beside a lake cannot wear under. Any more would leave the land
	 * higher as far as the lake's level is known than right past it, along the lattice. Water stands at
	 * whole heights and blocks are cut at halves, so half a block would leave the shore in tatters.
	 */
	private static final double SHORE_HOLD = 0.25;

	/**
	 * Fall per block of the ground a lake holds up, right beside it, and how that steepens with each
	 * block. It soon falls faster than any mountainside. At an even fall, a lake high on a mountain
	 * would hold up the land for a kilometre around, and bury what lies below.
	 */
	private static final double BANK_FALL = 0.5;
	private static final double BANK_STEEPENING = 0.03;

	/**
	 * Fall per block of the sediment where a level floor runs out over lower land, how much steeper or
	 * gentler it is from place to place, and how far humps and hollows stand out, per block of drop.
	 */
	private static final double FAN_FALL = 0.12;
	private static final double FAN_FALL_RANGE = 2.0;
	private static final double FAN_HUMPS = 0.45;

	/** How much closer together the humps lie than the changes of the fall. */
	private static final double HUMP_SCALE = 5.0;

	/** Furthest the flat top of the rim reaches from the edge. */
	private static final double RIM_WIDTH = 48.0;

	/** Nodes on each side of a place that {@link Lattice#smoothAt} reads. */
	private static final int READ_NODES = 2;

	/** Stands for no level floor. */
	static final double NO_FLAT = Double.NEGATIVE_INFINITY;

	/** Stands for no lower limit at all. */
	private static final double NO_LIMIT = -1e4;

	/** No lakes at all. Holds no grid: a solved window keeps its lakes for as long as it lives. */
	private static final LakeGrid NONE = new LakeGrid(null, null);

	/** Water level at each node, or {@link DrainageSample#NO_LAKE}. Null where there are none. */
	private final Lattice levels;

	/** Lowest height the lakes and level floors allow, or null where there are none. */
	private final Lattice lowest;

	private LakeGrid(final Lattice levels, final Lattice lowest) {
		this.levels = levels;
		this.lowest = lowest;
	}

	/**
	 * @param levels water level at each node, or {@link DrainageSample#NO_LAKE}
	 * @param cutOff nodes in closed basins, which the sea must not get into
	 * @param flat   level that sediment fills each node to, or {@link #NO_FLAT}
	 * @param wander noise around zero that shapes the rim
	 */
	static LakeGrid of(
			final Lattice levels, final boolean[] cutOff, final double[] flat,
			final ErosionGrid uplift, final FractalNoise2D wander) {
		double[] level = levels.values();

		if (Arrays.stream(level).allMatch(value -> value == DrainageSample.NO_LAKE)
				&& !anyRim(cutOff)
				&& Arrays.stream(flat).allMatch(value -> value == NO_FLAT)) {
			return NONE;
		}

		int size = levels.size();

		// The rim whose bank stands highest at each node.
		double[] rim = new double[level.length];
		Arrays.fill(rim, NO_LIMIT);

		GridSweep.run(size, levels.cell(), (c, from, blocks) -> {
			boolean keepsSeaOut = cutOff[c] != cutOff[from];
			double water = Math.max(Math.max(level[c], level[from]),
					keepsSeaOut ? WindowSolver.SHORE : NO_LIMIT);

			if ((level[c] != level[from] || keepsSeaOut) && water + RIM > rim[c]
					&& water + LEAST_SHORE > uplift.heightAt(
							levels.originX() + c % size * levels.cell(),
							levels.originZ() + c / size * levels.cell())) {
				rim[c] = water + RIM;
			}
		});
		double[] bank = slopedAway(rim, size, levels.cell());

		double[] raised = new double[level.length];
		double[] ground = new double[level.length];
		double[] low = new double[level.length];

		IntStream.range(0, low.length).parallel().forEach(c -> {
			double x = levels.originX() + c % size * levels.cell();
			double z = levels.originZ() + c / size * levels.cell();
			double width = RIM_WIDTH * Math.clamp(0.5 + wander.sample(x, z), 0.0, 1.0);
			raised[c] = Math.max(NO_LIMIT, Math.min(rim[c], bank[c] + BANK_FALL * width));
			ground[c] = uplift.heightAt(x, z);
			low[c] = level[c] == DrainageSample.NO_LAKE ? NO_LIMIT
					: Math.min(level[c] + SHORE_HOLD, ground[c]);
		});

		// Around a lake the limit falls away as a bank does. Dropped at once, it would be smoothed
		// into the shore and leave a chasm there.
		double[] held = slopedAway(low.clone(), size, levels.cell());

		// Where a gap lets it out over lower land, sediment runs down in a fan. It passes no ridge.
		double[] sediment = spreadSediment(levels, flat, ground, wander);
		double[] filled = sediment;

		for (int step = 0; step < READ_NODES; step++) {
			filled = widened(filled, size);
		}

		for (int c = 0; c < low.length; c++) {
			double shore = level[c] == DrainageSample.NO_LAKE ? Math.min(held[c], ground[c]) : low[c];
			low[c] = Math.max(Math.max(raised[c], shore), filled[c]);
		}

		return new LakeGrid(levels,
				new Lattice(levels.originX(), levels.originZ(), levels.cell(), size, low));
	}

	/**
	 * Lets the ground fall away on all sides of the nodes that have a height.
	 *
	 * @param tops height of each node, or {@link #NO_LIMIT}. Becomes that of the node each one's slope
	 *             comes down from
	 * @return the height of the slope at each node
	 */
	private static double[] slopedAway(final double[] tops, final int size, final double cell) {
		double[] height = tops.clone();
		double[] away = new double[tops.length];

		GridSweep.run(size, cell, (c, from, blocks) -> {
			double further = away[from] + blocks;
			double sloped = tops[from] - further * (BANK_FALL + BANK_STEEPENING * further);

			if (sloped > height[c]) {
				height[c] = sloped;
				away[c] = further;
				tops[c] = tops[from];
			}
		});

		return height;
	}

	private static double[] spreadSediment(
			final Lattice levels, final double[] flat, final double[] ground,
			final FractalNoise2D wander) {
		int size = levels.size();
		double[] sediment = new double[ground.length];
		double[] source = new double[ground.length];
		double[] fall = new double[ground.length];

		IntStream.range(0, ground.length).parallel().forEach(c -> {
			sediment[c] = flat[c] > ground[c] ? flat[c] : NO_LIMIT;
			source[c] = sediment[c];
			fall[c] = FAN_FALL * Math.exp(FAN_FALL_RANGE * wander.sample(
					levels.originX() + c % size * levels.cell(),
					levels.originZ() + c / size * levels.cell()));
		});

		GridSweep.run(size, levels.cell(), (c, from, blocks) -> {
			double spread = sediment[from] - fall[c] * blocks;

			if (spread > sediment[c] && spread > ground[c]) {
				sediment[c] = spread;
				source[c] = source[from];
			}
		});

		IntStream.range(0, ground.length).parallel().forEach(c -> {
			double humps = FAN_HUMPS * (source[c] - sediment[c]) * wander.sample(
					HUMP_SCALE * (levels.originX() + c % size * levels.cell()),
					HUMP_SCALE * (levels.originZ() + c / size * levels.cell()));
			sediment[c] = Math.max(sediment[c] + humps, flat[c] > ground[c] ? flat[c] : NO_LIMIT);
		});

		return sediment;
	}

	/** Gives nodes without a limit the highest one beside them. Read between the two, it would dip at the edge. */
	private static double[] widened(final double[] limits, final int size) {
		double[] wide = limits.clone();

		IntStream.range(0, limits.length).parallel().forEach(c -> {
			if (limits[c] != NO_LIMIT) {
				return;
			}

			for (int j = Math.max(0, c / size - 1); j <= Math.min(size - 1, c / size + 1); j++) {
				for (int i = Math.max(0, c % size - 1); i <= Math.min(size - 1, c % size + 1); i++) {
					wide[c] = Math.max(wide[c], limits[j * size + i]);
				}
			}
		});

		return wide;
	}

	/** Whether some nodes lie in closed basins and others do not. */
	private static boolean anyRim(final boolean[] cutOff) {
		for (boolean value : cutOff) {
			if (value != cutOff[0]) {
				return true;
			}
		}

		return false;
	}

	/** Lowest the ground may lie here. In a lake, this is its bed. */
	double lowestAt(final double x, final double z) {
		return lowest == null ? NO_LIMIT : lowest.smoothAt(x, z);
	}

	/**
	 * True where this point is under a lake, whose bed neither rises nor wears. A lake's level is
	 * known a little past its shore as well, where the land stands over it.
	 */
	boolean covers(final double x, final double z, final double uplift) {
		return lowest != null && uplift < levels.nearest(x, z)
				&& lowest.smoothAt(x, z) < levels.nearest(x, z);
	}

	void writeTo(final DataOutputStream out) throws IOException {
		out.writeBoolean(lowest != null);

		if (lowest != null) {
			levels.writeTo(out);
			lowest.writeTo(out);
		}
	}

	static LakeGrid readFrom(final DataInputStream in) throws IOException {
		return in.readBoolean()
				? new LakeGrid(Lattice.readFrom(in), Lattice.readFrom(in)) : NONE;
	}

	LakeGrid crop(final double centreX, final double centreZ, final double half) {
		return lowest == null ? this : new LakeGrid(
				levels.crop(centreX, centreZ, half), lowest.crop(centreX, centreZ, half));
	}
}
