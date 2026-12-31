// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;

/**
 * Where a lake ends, on ground read closer together than the lattice. Lakes at one level that low
 * ground may join are taken as one.
 *
 * <p>The lattice misses trenches and ridges narrower than its cells. The water is therefore
 * followed over low ground past the lattice's shore. Where it would run out of the hollow, it
 * stands no higher than the lowest way out, as it would on its own. A lake that sinks can fall
 * apart into several, each at the level of its own sill, and what is left too shallow is gone.
 *
 * <p>Low ground the water is not joined to, behind a thin ridge, is no lake. Lake and low ground
 * beyond are parted along the crest between them: both are flooded upward at once, and each keeps
 * what it reaches first. The lake then ends on land over its water, close to its shore.
 */
final class LakeShore {
	/** Cells past the lattice's shore up to which the water is followed. */
	static final int REACH = 4;

	/**
	 * Cells around low ground beyond the lake in which land is parted between the two. Further away
	 * all of it is the lake's.
	 */
	private static final int PARTED = 2 * REACH;

	/** Points along the side of a cell. Odd, so that one lies on the node the lattice read. */
	private static final int POINTS = 15;
	private static final int CELL_POINTS = POINTS * POINTS;
	private static final int NODE = CELL_POINTS / 2;

	/**
	 * Points from its water up to which land over a lake is the lake's. Land that is cannot wear
	 * under the water, so with more of it the lake would shut valleys that pass it by.
	 */
	private static final int SHORE_POINTS = 3;

	private static final int[] STEP_X = {1, 0, -1, 0};
	private static final int[] STEP_Z = {0, 1, 0, -1};

	/** Blocks a lake stands under its sill at least, since the sill may dip between two points. */
	private static final double UNDER_SILL = 0.5;

	/** Stands for the lake as the lattice has it, at its full level. */
	static final Water WHOLE = new Water(Double.NaN);

	/** One body of water. Two are the same only if they are one object. */
	static final class Water {
		final double level;

		Water(final double level) {
			this.level = level;
		}
	}

	private static final byte UNKNOWN = 0;
	private static final byte LAKE = 1;
	private static final byte BEYOND = 2;

	/**
	 * The lattice a lake was found on.
	 *
	 * @param leastDepth depth in blocks below which there is no lake
	 */
	record Frame(
			HeightField ground, double originX, double originZ, double cell, int width, int depth,
			double leastDepth) {
		/** Whether there is such a cell at most this many steps away. */
		boolean isNear(final int number, final int reach, final IntPredicate cells) {
			int x = number % width;
			int z = number / width;

			for (int nz = Math.max(0, z - reach); nz <= Math.min(depth - 1, z + reach); nz++) {
				for (int nx = Math.max(0, x - reach); nx <= Math.min(width - 1, x + reach); nx++) {
					if (cells.test(nz * width + nx)) {
						return true;
					}
				}
			}

			return false;
		}

		void forEachAround(final int number, final int reach, final IntConsumer cells) {
			int x = number % width;
			int z = number / width;

			for (int nz = Math.max(0, z - reach); nz <= Math.min(depth - 1, z + reach); nz++) {
				for (int nx = Math.max(0, x - reach); nx <= Math.min(width - 1, x + reach); nx++) {
					cells.accept(nz * width + nx);
				}
			}
		}
	}

	/** Shared by all cells where every point can be lake at its full level. */
	private static final Water[] ALL_WHOLE = new Water[0];

	/**
	 * For the cells along the shore and those of lakes that sank, the water at each point, or null
	 * where there can be none. Other cells of the lake are left out, as are those it does not get to.
	 */
	private final Map<Integer, Water[]> waters = new HashMap<>();

	/** A cell through which a lake would run out, and how low the ground lies on its way there. */
	record Gap(int cell, double height) {
	}

	/** Used up once the shore is found. */
	private static final class Search {
		private final Frame frame;
		private final double level;
		private final Set<Integer> lake;

		/** Cells that water leaves by itself, once it has got to their node. Null to stop at the end of the reach. */
		private final IntPredicate waysOut;
		private final IntPredicate enters;
		private final Set<Integer> notEntered = new HashSet<>();
		private final Map<Integer, Integer> places = new HashMap<>();
		private final List<Cell> cells = new ArrayList<>();
		private final List<Point> ends = new ArrayList<>();

		/**
		 * @param joined the points under water that is joined to the lake
		 * @param sill   how high water has to stand at a point to run out, or infinite
		 * @param water  the lake that a point belongs to, once it has sunk
		 */
		private record Cell(
				int number, float[] height, byte[] side, BitSet joined, float[] sill, Water[] water) {
		}

		/** A point: its cell, by its place in the list, and its place in the cell. */
		private record Point(int cell, int inCell) {
		}

		private record Flooded(float level, int number, Point point) {
			static final Comparator<Flooded> LOWEST_FIRST =
					Comparator.comparingDouble(Flooded::level).thenComparingInt(Flooded::number)
							.thenComparingInt(flooded -> flooded.point.inCell);
		}

		Search(
				final Frame frame, final double level, final Set<Integer> lake,
				final IntPredicate enters, final IntPredicate waysOut) {
			this.frame = frame;
			this.level = level;
			this.lake = lake;
			this.waysOut = waysOut;
			this.enters = enters;
		}

		private void add(final Cell cell) {
			places.put(cell.number, cells.size());
			cells.add(cell);
		}

		private Cell read(final int number) {
			float[] height = new float[CELL_POINTS];

			for (int p = 0; p < CELL_POINTS; p++) {
				height[p] = (float) frame.ground.heightAt(
						frame.originX + (number % frame.width + (p % POINTS + 0.5) / POINTS) * frame.cell,
						frame.originZ + (number / frame.width + (p / POINTS + 0.5) / POINTS) * frame.cell);
			}

			float[] sill = new float[CELL_POINTS];
			Arrays.fill(sill, Float.POSITIVE_INFINITY);

			return new Cell(number, height, new byte[CELL_POINTS], new BitSet(CELL_POINTS), sill,
					new Water[CELL_POINTS]);
		}

		void run(final Set<Integer> along) {
			readAll(along);
			follow();

			if (!ends.isEmpty()) {
				readAll(insideOfSinking());
				ends.clear();
				cells.forEach(cell -> cell.joined.clear());
				follow();
				findSills();
				sink();
			}

			markUnjoined();
			part();
			leaveFarLand();
		}

		/** The lowest way out. */
		List<Gap> gaps(final Set<Integer> along) {
			List<Gap> gaps = new ArrayList<>();
			readAll(along);
			follow();

			if (ends.isEmpty()) {
				return gaps;
			}

			Map<Point, Point> onward = findSills();
			Point lowest = null;

			for (int c = 0; c < cells.size(); c++) {
				for (int p = 0; p < CELL_POINTS; p++) {
					if (cells.get(c).sill[p] != Float.POSITIVE_INFINITY && isSurelyLake(cells.get(c), p)) {
						Point point = new Point(c, p);
						lowest = lowest == null || isLower(point, lowest) ? point : lowest;
					}
				}
			}

			for (Point at = lowest; at != null; at = onward.get(at)) {
				Cell cell = cells.get(at.cell);

				if (!lake.contains(cell.number)) {
					gaps.add(new Gap(cell.number, cell.sill[at.inCell]));
				}
			}

			return gaps;
		}

		/** Equal ones go by place, the same in every lattice. */
		private boolean isLower(final Point one, final Point other) {
			Cell a = cells.get(one.cell);
			Cell b = cells.get(other.cell);
			int order = Float.compare(a.sill[one.inCell], b.sill[other.inCell]);
			order = order == 0 ? Integer.compare(a.number, b.number) : order;

			return order < 0 || order == 0 && one.inCell < other.inCell;
		}

		private void readAll(final Set<Integer> numbers) {
			numbers.parallelStream().map(this::read).toList().forEach(this::add);
		}

		/** The cells left out so far of the waters that run out somewhere. */
		private Set<Integer> insideOfSinking() {
			Set<Integer> found = new HashSet<>();
			ArrayDeque<Integer> open = new ArrayDeque<>();

			for (Point end : ends) {
				if (found.add(cells.get(end.cell).number)) {
					open.add(cells.get(end.cell).number);
				}
			}

			while (!open.isEmpty()) {
				int number = open.remove();

				for (int k = 0; k < STEP_X.length; k++) {
					Integer next = besideCell(number, k);

					if (next != null && mayHoldWater(next) && found.add(next)) {
						open.add(next);
					}
				}
			}

			found.removeAll(places.keySet());

			return found;
		}

		private boolean mayHoldWater(final int number) {
			Integer place = places.get(number);

			return place == null ? lake.contains(number) : !cells.get(place).joined.isEmpty();
		}

		/** Follows the water, and finds where it would run out. */
		private void follow() {
			ArrayDeque<Point> open = new ArrayDeque<>();

			for (int c = 0; c < cells.size(); c++) {
				for (int p = 0; p < CELL_POINTS; p++) {
					if (isSurelyLake(cells.get(c), p)) {
						cells.get(c).joined.set(p);
						open.add(new Point(c, p));
					}
				}
			}

			while (!open.isEmpty()) {
				Point from = open.remove();
				Cell cell = cells.get(from.cell);

				for (int k = 0; k < STEP_X.length; k++) {
					Integer number = beside(cell.number, from.inCell, k);

					if (number == null || lake.contains(number) && !places.containsKey(number)
							|| number != cell.number && isWayOut(cell.number)) {
						continue;
					}

					if (!places.containsKey(number)) {
						if (!canEnter(number)) {
							if (waysOut == null) {
								ends.add(from);
							}

							continue;
						}

						add(read(number));
					}

					Point next = new Point(places.get(number), step(from.inCell, k));
					Cell entered = cells.get(next.cell);

					if (entered.height[next.inCell] < level && !entered.joined.get(next.inCell)) {
						entered.joined.set(next.inCell);
						open.add(next);

						if (next.inCell == NODE && isWayOut(number)) {
							ends.add(next);
						}
					}
				}
			}

		}

		private boolean isWayOut(final int number) {
			return waysOut != null && waysOut.test(number);
		}

		/**
		 * Floods from where the water runs out back into it.
		 *
		 * @return for each point the next one on its way out
		 */
		private Map<Point, Point> findSills() {
			Map<Point, Point> onward = new HashMap<>();
			PriorityQueue<Flooded> open = new PriorityQueue<>(Flooded.LOWEST_FIRST);

			for (Point end : ends) {
				Cell cell = cells.get(end.cell);

				if (cell.sill[end.inCell] == Float.POSITIVE_INFINITY) {
					cell.sill[end.inCell] = cell.height[end.inCell];
					cell.side[end.inCell] = BEYOND;
					open.add(new Flooded(cell.height[end.inCell], cell.number, end));
				}
			}

			while (!open.isEmpty()) {
				Flooded from = open.remove();

				for (int k = 0; k < STEP_X.length; k++) {
					Point next = beside(from.point, k);

					if (next == null) {
						continue;
					}

					Cell cell = cells.get(next.cell);

					if (cell.joined.get(next.inCell)
							&& cell.sill[next.inCell] == Float.POSITIVE_INFINITY) {
						cell.sill[next.inCell] = Math.max(from.level, cell.height[next.inCell]);
						open.add(new Flooded(cell.sill[next.inCell], cell.number, next));

						if (waysOut != null) {
							onward.put(next, from.point);
						}
					}
				}
			}

			return onward;
		}

		/** Leaves in every hollow what its own sill holds back. */
		private void sink() {
			for (int c = 0; c < cells.size(); c++) {
				for (int p = 0; p < CELL_POINTS; p++) {
					if (isUnderSill(cells.get(c), p) && cells.get(c).side[p] == UNKNOWN) {
						fillHollow(new Point(c, p));
					}
				}
			}
		}

		private void fillHollow(final Point start) {
			double stands = levelUnder(cells.get(start.cell).sill[start.inCell]);
			List<Point> hollow = new ArrayList<>(List.of(start));
			cells.get(start.cell).side[start.inCell] = LAKE;
			boolean onNode = false;
			double deepest = 0.0;

			for (int i = 0; i < hollow.size(); i++) {
				Point from = hollow.get(i);
				Cell cell = cells.get(from.cell);
				deepest = Math.max(deepest, stands - cell.height[from.inCell]);
				onNode |= from.inCell == NODE && lake.contains(cell.number);

				for (int k = 0; k < STEP_X.length; k++) {
					Point next = beside(from, k);

					if (next != null && isUnderSill(cells.get(next.cell), next.inCell)
							&& cells.get(next.cell).side[next.inCell] == UNKNOWN) {
						cells.get(next.cell).side[next.inCell] = LAKE;
						hollow.add(next);
					}
				}
			}

			// A dent the lattice has no lake in was only flooded from beside it.
			boolean stays = onNode && deepest >= frame.leastDepth;
			Water water = new Water(stands);

			for (Point point : hollow) {
				Cell cell = cells.get(point.cell);
				cell.side[point.inCell] = stays ? LAKE : BEYOND;
				cell.water[point.inCell] = stays ? water : null;
			}
		}

		private static boolean isUnderSill(final Cell cell, final int p) {
			return cell.sill[p] != Float.POSITIVE_INFINITY && cell.height[p] < levelUnder(cell.sill[p]);
		}

		private static double levelUnder(final float sill) {
			return Math.floor(sill - UNDER_SILL);
		}

		/** Marks low ground behind a ridge, and water that keeps its full level. */
		private void markUnjoined() {
			for (Cell cell : cells) {
				for (int p = 0; p < CELL_POINTS; p++) {
					if (cell.height[p] < level && !cell.joined.get(p)) {
						cell.side[p] = BEYOND;
					} else if (cell.joined.get(p) && cell.sill[p] == Float.POSITIVE_INFINITY) {
						cell.side[p] = LAKE;
					}
				}
			}
		}

		/** Floods up from all marked ground at once. Equal levels go by place, the same in every lattice. */
		private void part() {
			PriorityQueue<Flooded> open = new PriorityQueue<>(Flooded.LOWEST_FIRST);
			Set<Integer> parted = cellsToPart();

			for (int c : parted) {
				Cell cell = cells.get(c);

				for (int p = 0; p < CELL_POINTS; p++) {
					if (cell.side[p] != UNKNOWN && isAtUnknown(c, p)) {
						open.add(new Flooded(cell.height[p], cell.number, new Point(c, p)));
					}
				}
			}

			while (!open.isEmpty()) {
				Flooded from = open.remove();
				Cell source = cells.get(from.point.cell);

				for (int k = 0; k < STEP_X.length; k++) {
					Point next = beside(from.point, k);

					if (next == null || !parted.contains(next.cell)) {
						continue;
					}

					Cell cell = cells.get(next.cell);

					if (cell.side[next.inCell] == UNKNOWN) {
						cell.side[next.inCell] = source.side[from.point.inCell];
						cell.water[next.inCell] = source.water[from.point.inCell];
						open.add(new Flooded(Math.max(from.level, cell.height[next.inCell]),
								cell.number, next));
					}
				}
			}
		}

		/** Takes land from the lake that lies too far from its water. */
		private void leaveFarLand() {
			List<BitSet> far = cells.parallelStream().map(this::farLand).toList();

			for (int c = 0; c < cells.size(); c++) {
				byte[] side = cells.get(c).side;
				far.get(c).stream().forEach(p -> side[p] = BEYOND);
			}
		}

		private BitSet farLand(final Cell cell) {
			BitSet far = new BitSet(CELL_POINTS);

			for (int p = 0; p < CELL_POINTS; p++) {
				if (cell.side[p] != BEYOND && !isUnder(cell, p, cell.water[p])
						&& !isNearWater(cell.number, p, cell.water[p])) {
					far.set(p);
				}
			}

			return far;
		}

		private boolean isNearWater(final int number, final int inCell, final Water water) {
			for (int dz = -SHORE_POINTS; dz <= SHORE_POINTS; dz++) {
				for (int dx = -SHORE_POINTS; dx <= SHORE_POINTS; dx++) {
					if (dx * dx + dz * dz <= SHORE_POINTS * SHORE_POINTS
							&& isUnder(number, inCell % POINTS + dx, inCell / POINTS + dz, water)) {
						return true;
					}
				}
			}

			return false;
		}

		/** Whether a point, counted from the corner of a cell and maybe outside it, is under this water. */
		private boolean isUnder(final int number, final int pointX, final int pointZ, final Water water) {
			int x = number % frame.width + Math.floorDiv(pointX, POINTS);
			int z = number / frame.width + Math.floorDiv(pointZ, POINTS);

			if (x < 0 || z < 0 || x >= frame.width || z >= frame.depth) {
				return false;
			}

			int other = z * frame.width + x;
			Integer place = places.get(other);

			// Cells of the lake that were left out lie inside it, at its full level.
			return place == null ? water == null && lake.contains(other)
					: isUnder(cells.get(place), Math.floorMod(pointZ, POINTS) * POINTS
							+ Math.floorMod(pointX, POINTS), water);
		}

		/** @param water a lake that sank, or null for the one at its full level */
		private boolean isUnder(final Cell cell, final int p, final Water water) {
			return cell.side[p] != BEYOND && cell.water[p] == water
					&& cell.height[p] < (water == null ? level : water.level);
		}

		/** True where the flood can go on from a point. */
		private boolean isAtUnknown(final int c, final int p) {
			for (int k = 0; k < STEP_X.length; k++) {
				Point next = beside(new Point(c, p), k);

				if (next != null && cells.get(next.cell).side[next.inCell] == UNKNOWN) {
					return true;
				}
			}

			return false;
		}

		private Set<Integer> cellsToPart() {
			Set<Integer> parted = new HashSet<>();

			for (Cell cell : cells) {
				boolean any = false;

				for (byte side : cell.side) {
					any |= side == BEYOND;
				}

				for (Water water : cell.water) {
					any |= water != null;
				}

				if (any) {
					frame.forEachAround(cell.number, PARTED, number -> {
						Integer place = places.get(number);

						if (place != null) {
							parted.add(place);
						}
					});
				}
			}

			return parted;
		}

		/** True on a node of the lake, and under water at the side of cells that are left out. */
		private boolean isSurelyLake(final Cell cell, final int p) {
			if (!lake.contains(cell.number)) {
				return false;
			}

			if (p == NODE) {
				return true;
			}

			for (int k = 0; k < STEP_X.length && cell.height[p] < level; k++) {
				Integer number = beside(cell.number, p, k);

				if (number != null && lake.contains(number) && !places.containsKey(number)) {
					return true;
				}
			}

			return false;
		}

		private boolean canEnter(final int number) {
			boolean can = !notEntered.contains(number) && enters.test(number);

			if (!can) {
				notEntered.add(number);
			}

			return can;
		}

		/** The cell one step away from a point, or null at the end of the lattice. */
		private Integer beside(final int number, final int inCell, final int k) {
			int x = number % frame.width + Math.floorDiv(inCell % POINTS + STEP_X[k], POINTS);
			int z = number / frame.width + Math.floorDiv(inCell / POINTS + STEP_Z[k], POINTS);

			return x < 0 || z < 0 || x >= frame.width || z >= frame.depth ? null : z * frame.width + x;
		}

		private Integer besideCell(final int number, final int k) {
			int x = number % frame.width + STEP_X[k];
			int z = number / frame.width + STEP_Z[k];

			return x < 0 || z < 0 || x >= frame.width || z >= frame.depth ? null : z * frame.width + x;
		}

		/** The point one step away, or null outside the cells read so far. */
		private Point beside(final Point from, final int k) {
			Integer number = beside(cells.get(from.cell).number, from.inCell, k);
			Integer place = number == null ? null : places.get(number);

			return place == null ? null : new Point(place, step(from.inCell, k));
		}

		private static int step(final int inCell, final int k) {
			return Math.floorMod(inCell / POINTS + STEP_Z[k], POINTS) * POINTS
					+ Math.floorMod(inCell % POINTS + STEP_X[k], POINTS);
		}
	}

	/**
	 * @param lake  every cell the lattice has under the lake
	 * @param along the cells to begin with: all beside the lake, and those of its own that touch them
	 */
	LakeShore(final Frame frame, final double level, final Set<Integer> lake, final Set<Integer> along) {
		Search search = new Search(frame, level, lake,
				number -> frame.isNear(number, REACH, lake::contains), null);
		search.run(along);

		for (Search.Cell cell : search.cells) {
			Water[] points = new Water[CELL_POINTS];
			boolean allWhole = true;

			for (int p = 0; p < CELL_POINTS; p++) {
				points[p] = cell.side[p] == BEYOND ? null : cell.water[p] == null ? WHOLE : cell.water[p];
				allWhole &= points[p] == WHOLE;
			}

			waters.put(cell.number, allWhole ? ALL_WHOLE : points);
		}
	}

	/**
	 * Where a lake would run out at a gap the lattice has not seen. Empty if there is none.
	 *
	 * @param along   cells to begin with, beside the lake and its own that touch them
	 * @param enters  cells through which a way out may lead
	 * @param waysOut those of them where water would stand lower
	 */
	static List<Gap> gaps(
			final Frame frame, final double level, final Set<Integer> lake, final Set<Integer> along,
			final IntPredicate enters, final IntPredicate waysOut) {
		return new Search(frame, level, lake, enters, waysOut).gaps(along);
	}

	/**
	 * The water a place lies under, or on the land right around it. Null for none, and {@link #WHOLE}
	 * for the lake at its full level.
	 *
	 * @param inLake whether the lattice has the cell under the lake
	 * @param shareX how far into the cell the place lies, from 0 to 1
	 */
	Water at(final int number, final boolean inLake, final double shareX, final double shareZ) {
		Water[] points = waters.get(number);

		if (points == null) {
			return inLake ? WHOLE : null;
		}

		return points == ALL_WHOLE ? WHOLE
				: points[(int) (shareZ * POINTS) * POINTS + (int) (shareX * POINTS)];
	}
}
