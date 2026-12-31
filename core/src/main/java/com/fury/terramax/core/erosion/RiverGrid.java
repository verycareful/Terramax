// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.fluvial.RiversBeside;
import com.fury.terramax.core.util.FractalNoise2D;
import com.fury.terramax.core.util.SharedTiles;
import java.util.Arrays;
import java.util.stream.Stream;

/** The large rivers and the lakes around a window, and how low they let the ground wear. */
final class RiverGrid {
	/** Blocks past the solved square, as in {@link StyleGrid}. */
	private static final double BORDER = 128.0;

	/** A node this many cells from a river, just over half a cell's diagonal, counts as on it. */
	private static final double ON_RIVER_CELLS = 0.75;

	/** Blocks the ground along a river is held over its water, too little to fill a block more. */
	private static final double OVER_WATER = 0.4;

	/**
	 * Rise per block of the ground held beside a river. On a coarse grid the nodes that hold it
	 * lie well off the water, and holding them at its level would leave a row of dents.
	 */
	private static final double HELD_RISE = 0.6;

	/** Fall per block of the lowest ground, going away from a river. */
	private static final double FLOOR_FALL = 0.06;

	/** Rise per block of the lowest ground, going away from a lower river: a valley side. */
	private static final double FLOOR_RISE = 0.6;

	/** Rise per block of the slope a river cuts into a lake's bank, and blocks beside the lake it leaves whole. */
	private static final double RIM_CUT = 1.2;
	private static final double RIM_KEPT = 24.0;

	/** Stands for no floor at all. */
	private static final double NO_FLOOR = -1e4;

	/** Fall per block of the level the ground wears down to, from the rim of a basin below the sea inward. */
	private static final double SHORE_FALL = 0.25;

	private final DrainageMap drainage;
	private final double cell;
	private final double originX;
	private final double originZ;
	private final int size;

	/** Height the ground is held at on a river, NaN elsewhere. */
	private final double[] held;

	private final Lattice floor;

	/** Nodes in closed basins, which the sea does not get into. */
	private final boolean[] cutOff;

	/** Level that sediment fills each node to, or {@link LakeGrid#NO_FLAT}. */
	private final double[] flat;

	/** Level the ground wears down to, without a step at the rim of a closed basin. */
	private final Lattice shore;
	private final LakeGrid lakes;

	/** What a tile knows of its nodes. Null where there is nothing. */
	record RiverTile(double[] held, double[] lakeLevel, boolean[] cutOff, double[] shore, double[] flat) {
	}

	/**
	 * @param shared rivers looked up on this grid's nodes
	 * @param wander noise around zero that shapes the shores of lakes
	 * @param cell   blocks between the nodes rivers are looked up at
	 */
	RiverGrid(
			final DrainageMap drainage, final SharedTiles<RiverTile> shared,
			final ErosionGrid uplift,
			final FractalNoise2D wander, final double cell,
			final double centreX, final double centreZ, final double half) {
		this.drainage = drainage;
		this.cell = cell;
		this.size = (int) (2.0 * (half + BORDER) / cell) + 1;
		this.originX = centreX - half - BORDER;
		this.originZ = centreZ - half - BORDER;
		this.held = new double[size * size];
		this.cutOff = new boolean[size * size];
		double[] level = new double[size * size];
		double[] lakeLevel = new double[size * size];
		this.flat = new double[size * size];

		shared.read(Math.round(originX / cell), Math.round(originZ / cell), size, (tile, from, to) -> {
			held[to] = tile.held() == null ? Double.NaN : tile.held()[from];
			lakeLevel[to] = tile.lakeLevel() == null ? DrainageSample.NO_LAKE : tile.lakeLevel()[from];
			cutOff[to] = tile.cutOff() != null && tile.cutOff()[from];
			level[to] = tile.shore() == null ? WindowSolver.SHORE : tile.shore()[from];
			flat[to] = tile.flat() == null ? LakeGrid.NO_FLAT : tile.flat()[from];
		});

		this.lakes = LakeGrid.of(new Lattice(originX, originZ, cell, size, lakeLevel), cutOff, flat,
				uplift, wander);
		this.shore = graded(level);

		this.floor = findFloor(uplift);
	}

	static SharedTiles<RiverTile> tiles(final DrainageMap drainage, final double cell) {
		return WindowTiles.of(cell, (firstX, firstZ, side) -> {
			double[] held = new double[side * side];
			double[] lakeLevel = new double[side * side];
			boolean[] cutOff = new boolean[side * side];
			double[] shore = new double[side * side];
			double[] flat = new double[side * side];
			boolean anyCutOff = false;
			boolean anyBelow = false;
			boolean anyFlat = false;
			boolean anyRiver = false;
			boolean anyLake = false;

			for (int c = 0; c < held.length; c++) {
				double x = (firstX + c % side) * cell;
				double z = (firstZ + c / side) * cell;
				double lake = drainage.lakeSurfaceAt(x, z);
				cutOff[c] = drainage.isCutOff(x, z);
				shore[c] = drainage.shoreAt(x, z);
				flat[c] = drainage.sedimentAt(x, z);
				// A lake at the level of the sea is held by the same shores.
				boolean inLake = lake > WindowSolver.SHORE
						|| lake != DrainageSample.NO_LAKE && cutOff[c];
				held[c] = heldBy(drainage.riversBeside(x, z).holding().at(x, z), drainage,
						ON_RIVER_CELLS * cell, Double.POSITIVE_INFINITY, x, z);
				lakeLevel[c] = inLake ? lake : DrainageSample.NO_LAKE;
				anyRiver |= !Double.isNaN(held[c]);
				anyLake |= inLake;
				anyCutOff |= cutOff[c];
				anyBelow |= shore[c] < WindowSolver.SHORE;
				anyFlat |= flat[c] != LakeGrid.NO_FLAT;
			}

			return new RiverTile(anyRiver ? held : null, anyLake ? lakeLevel : null,
					anyCutOff ? cutOff : null, anyBelow ? shore : null, anyFlat ? flat : null);
		});
	}

	private static double heldBy(
			final RiverSample river, final DrainageMap drainage, final double reach, final double uplift,
			final double x, final double z) {
		if (!river.onWater() && river.distance() >= reach) {
			return Double.NaN;
		}

		// The highest summits are eased once the ground is solved, and the water is not.
		double level = river.level() > WindowSolver.SHORE || drainage.isCutOff(x, z)
				? SummitEasing.undo(river.level() + OVER_WATER) : WindowSolver.SHORE;

		return Math.max(level, Math.min(uplift, level + HELD_RISE * river.edge()));
	}

	private double nodeX(final int c) {
		return originX + c % size * cell;
	}

	private double nodeZ(final int c) {
		return originZ + c / size * cell;
	}

	LakeGrid lakes() {
		return lakes;
	}

	/** The rivers beside one place, looked up once for all that is asked about them. */
	final class Beside {
		private final double x;
		private final double z;
		private final RiversBeside rivers;
		private final RiverSample holding;

		private Beside(final double x, final double z) {
			this.x = x;
			this.z = z;
			this.rivers = drainage.riversBeside(x, z);
			this.holding = rivers.holding().at(x, z);
		}

		/** The height a river holds the ground at, on it and within {@code reach} of its middle. NaN elsewhere. */
		double heldAt(final double reach, final double uplift) {
			return heldBy(holding, drainage, reach, uplift, x, z);
		}

		/**
		 * The height that a steep river cuts the ground down to, on it and within {@code reach} of its
		 * middle. {@link Double#POSITIVE_INFINITY} elsewhere.
		 */
		double cutAt(final double reach) {
			double level = rivers.steepLevelAt(x, z, reach);

			return Double.isNaN(level) ? Double.POSITIVE_INFINITY : SummitEasing.undo(level);
		}

		/**
		 * Lowest the ground may lie for the lakes around it. A river that passes well clear of a lake
		 * cuts a slope into the bank of its rim.
		 */
		double lakeFloor() {
			double floor = lakes.lowestAt(x, z);
			RiverSample river = rivers.at(x, z);

			if (river.distance() == Double.MAX_VALUE
					|| river.level() + RIM_CUT * river.edge() >= floor || isLakeNear(x, z)) {
				return floor;
			}

			return river.level() + RIM_CUT * Math.max(0.0, river.edge());
		}
	}

	Beside beside(final double x, final double z) {
		return new Beside(x, z);
	}

	private boolean isLakeNear(final double x, final double z) {
		for (int k = 0; k < Neighbours.COUNT; k++) {
			double nearX = x + Neighbours.DX[k] * RIM_KEPT;
			double nearZ = z + Neighbours.DZ[k] * RIM_KEPT;
			double lake = drainage.lakeSurfaceAt(nearX, nearZ);

			if (lake > WindowSolver.SHORE
					|| lake != DrainageSample.NO_LAKE && drainage.isCutOff(nearX, nearZ)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Lowest the ground may wear.
	 *
	 * <p>Without it, the land beside a river on high ground wears to the sea and leaves the
	 * river on a wall.
	 */
	double floorAt(final double x, final double z) {
		return floor.at(x, z);
	}

	/** The level the ground here wears down to: the sea's, or lower inside a closed basin below it. */
	double shoreAt(final double x, final double z) {
		return shore.at(x, z);
	}

	/** True in a closed basin. */
	boolean isCutOff(final double x, final double z) {
		return cutOff[nodeAt(x, z)];
	}

	/** Whether low ground here is not under the sea: in a closed basin, or under a lake that stands higher. */
	boolean isKeptFromSea(final double x, final double z) {
		return isCutOff(x, z) || drainage.lakeSurfaceAt(x, z) > WindowSolver.SHORE;
	}

	/** True where sediment covers ground of this height. */
	boolean isLevelled(final double uplift, final double x, final double z) {
		return uplift < flat[nodeAt(x, z)];
	}

	private int nodeAt(final double x, final double z) {
		return (int) Math.round((z - originZ) / cell) * size
				+ (int) Math.round((x - originX) / cell);
	}

	/** Without the grade, land on the two sides of a rim would wear toward levels far apart and part in a cliff. */
	private Lattice graded(final double[] level) {
		double[] graded = level.clone();

		if (Arrays.stream(level).anyMatch(height -> height < WindowSolver.SHORE)) {
			GridSweep.run(size, cell, (c, from, blocks) ->
					graded[c] = Math.max(graded[c], graded[from] - SHORE_FALL * blocks));
		}

		return new Lattice(originX, originZ, cell, size, graded);
	}

	private Lattice findFloor(final ErosionGrid uplift) {
		double[] falling = new double[held.length];
		double[] rising = new double[held.length];
		Arrays.fill(falling, Double.NEGATIVE_INFINITY);
		Arrays.fill(rising, Double.POSITIVE_INFINITY);

		for (int c = 0; c < held.length; c++) {
			if (!Double.isNaN(held[c])) {
				falling[c] = Math.min(held[c], uplift.heightAt(nodeX(c), nodeZ(c)));
				rising[c] = falling[c];
			}
		}

		// The two know nothing of each other, so each has a thread.
		Stream.<GridSweep.Relaxation>of(
				(c, from, blocks) ->
						falling[c] = Math.max(falling[c], falling[from] - FLOOR_FALL * blocks),
				(c, from, blocks) ->
						rising[c] = Math.min(rising[c], rising[from] + FLOOR_RISE * blocks))
				.parallel().forEach(relaxation -> GridSweep.run(size, cell, relaxation));

		double[] lowest = new double[held.length];

		for (int c = 0; c < lowest.length; c++) {
			lowest[c] = Math.max(NO_FLOOR, Math.min(falling[c], rising[c]));
		}

		return new Lattice(originX, originZ, cell, size, lowest);
	}
}
