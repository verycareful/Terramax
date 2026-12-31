// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;

/**
 * A bounded lattice that can be flooded, routed and accumulated.
 *
 * <p><b>Priority-flood is what makes the water surface monotonic.</b> After filling,
 * every cell that is not an outlet has a neighbour at or below it, and flow terminates
 * only at an outlet. A channel's elevation therefore cannot increase going downstream.
 * That is the invariant the entire fluvial design rests on, and it is <i>bought</i>
 * here by construction rather than checked for afterwards and patched.
 *
 * <p><b>Three passes, and each earns its place.</b> The flood produces filled
 * elevations and, as a by-product, a flood tree: the cell each cell was first reached
 * from. That tree is already a valid drainage network, but it follows the order the
 * flood expanded rather than the steepest way down, so a separate D8 pass takes over
 * wherever there is real relief. The flood tree stays as the fallback on flats, where
 * D8 has nothing to choose between and would otherwise leave a lake bottom undrained.
 *
 * <p>The order cells leave the heap is kept for a third reason. It rises monotonically
 * in filled elevation, so reversing it is a valid topological order for accumulation
 * and no separate sort is needed.
 *
 * <p><b>That order is the same in every lattice that covers the same ground.</b> Cells of
 * equal level leave by the height of their own ground, then by their place. Two lattices
 * therefore route a lake bed the same way and add up a river's water in the same order,
 * to the last bit. Lowest ground first also leads a river through the lowest part of a hollow,
 * where it would run once it has cut through the sill. Any order blind to the ground lays
 * rows of parallel channels across it.
 */
final class FlowLattice {
	/** Eight neighbours, in the order used to alternate cardinal and diagonal. */
	private static final int[] NEIGHBOUR_X = {1, 1, 0, -1, -1, -1, 0, 1};
	private static final int[] NEIGHBOUR_Z = {0, 1, 1, 1, 0, -1, -1, -1};

	private static final double DIAGONAL = Math.sqrt(2.0);

	private final int width;
	private final int depth;
	private final double spacing;
	private final double originX;
	private final double originZ;

	private final double[] surface;
	private final double[] filled;
	private final int[] downstream;
	private final double[] accumulated;

	private final int[] floodParent;
	private final int[] processOrder;

	/** Cells whose height is that of a gap beside the node. */
	private final BitSet gaps = new BitSet();

	public FlowLattice(
			final int width, final int depth, final double spacingBlocks,
			final double originX, final double originZ) {
		if (width <= 0 || depth <= 0) {
			throw new IllegalArgumentException("lattice must have positive extent");
		}

		this.width = width;
		this.depth = depth;
		this.spacing = spacingBlocks;
		this.originX = originX;
		this.originZ = originZ;

		int size = width * depth;
		this.surface = new double[size];
		this.filled = new double[size];
		this.floodParent = new int[size];
		this.downstream = new int[size];
		this.accumulated = new double[size];
		this.processOrder = new int[size];
	}

	public int width() {
		return width;
	}

	public int depth() {
		return depth;
	}

	public int size() {
		return width * depth;
	}

	public double spacing() {
		return spacing;
	}

	public double originX() {
		return originX;
	}

	public double originZ() {
		return originZ;
	}

	public int index(final int ix, final int iz) {
		return iz * width + ix;
	}

	public int cellX(final int i) {
		return i % width;
	}

	public int cellZ(final int i) {
		return i / width;
	}

	public double worldX(final int ix) {
		return originX + (ix + 0.5) * spacing;
	}

	public double worldZ(final int iz) {
		return originZ + (iz + 0.5) * spacing;
	}

	/** A cell's number in the world, the same in every lattice of this spacing. */
	long worldCell(final int i) {
		long x = Math.round(originX / spacing) + cellX(i);
		long z = Math.round(originZ / spacing) + cellZ(i);

		return worldCell(x, z);
	}

	/** The number of the cell this many cells from the world's origin. */
	static long worldCell(final long x, final long z) {
		return x << Integer.SIZE | z & 0xFFFFFFFFL;
	}

	public double surface(final int i) {
		return surface[i];
	}

	public double filled(final int i) {
		return filled[i];
	}

	public int downstream(final int i) {
		return downstream[i];
	}

	public double accumulated(final int i) {
		return accumulated[i];
	}

	int[] processOrder() {
		return processOrder;
	}

	/** True where the cell sits below its own filled level, so it is under water. */
	public boolean submerged(final int i) {
		return filled[i] > surface[i];
	}

	/**
	 * Lets water through a cell at the height of a gap that misses its node. The flood has to be run
	 * again after.
	 *
	 * @return whether the gap lies lower than what was known of the cell
	 */
	boolean openGap(final int i, final double height) {
		if (height >= surface[i]) {
			return false;
		}

		surface[i] = height;
		gaps.set(i);

		return true;
	}

	boolean isGap(final int i) {
		return gaps.get(i);
	}

	/** The ground at every cell, row by row, for the caller to fill in. */
	double[] surface() {
		return surface;
	}

	/**
	 * Priority-flood, after Barnes, Lehman and Mulla.
	 *
	 * <p>Outlets and cells on the lattice edge are open:
	 * water leaves there and nothing pools behind them. Everything else is raised to
	 * the level of the lowest rim it sits behind, which is by definition its spill
	 * elevation, so a depression comes out of this already knowing where it would
	 * overflow.
	 *
	 * @param outlet whether a cell lies on the bed of the sea
	 */
	public void floodFill(final IntPredicate outlet) {
		boolean[] seen = new boolean[size()];
		MinHeap open = new MinHeap(filled, surface, size());

		for (int i = 0; i < size(); i++) {
			int ix = cellX(i);
			int iz = cellZ(i);
			boolean edge = ix == 0 || iz == 0 || ix == width - 1 || iz == depth - 1;

			if (edge || outlet.test(i)) {
				filled[i] = surface[i];
				floodParent[i] = -1;
				seen[i] = true;
				open.push(i);
			}
		}

		int processed = 0;

		while (!open.isEmpty()) {
			int i = open.pop();
			processOrder[processed++] = i;

			int ix = cellX(i);
			int iz = cellZ(i);

			for (int n = 0; n < 8; n++) {
				int nx = ix + NEIGHBOUR_X[n];
				int nz = iz + NEIGHBOUR_Z[n];

				if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
					continue;
				}

				int j = index(nx, nz);

				if (seen[j]) {
					continue;
				}

				// The fill itself. A cell lower than the rim it sits behind is raised
				// to that rim, and a cell above it keeps its own height.
				filled[j] = Math.max(surface[j], filled[i]);
				floodParent[j] = i;
				seen[j] = true;
				open.push(j);
			}
		}
	}

	/**
	 * The highest level the flood could reach in each cell of a wider lattice, whatever lies
	 * there. Infinite where no outlet is known at all.
	 *
	 * <p>The flood itself lets water out over the edge, so its levels are the lowest there could
	 * be. These are the levels with the edge shut. Where both come out the same, what lies past
	 * the edge makes no difference.
	 *
	 * @param outlet as for the flood, but only what is an outlet in every wider lattice as well
	 */
	double[] highestLevels(final IntPredicate outlet) {
		double[] highest = new double[size()];
		Arrays.fill(highest, Double.POSITIVE_INFINITY);
		MinHeap open = new MinHeap(highest, surface, size());

		for (int i = 0; i < size(); i++) {
			if (outlet.test(i)) {
				highest[i] = surface[i];
				open.push(i);
			}
		}

		while (!open.isEmpty()) {
			int i = open.pop();
			int ix = cellX(i);
			int iz = cellZ(i);

			for (int nz = Math.max(0, iz - 1); nz <= Math.min(depth - 1, iz + 1); nz++) {
				for (int nx = Math.max(0, ix - 1); nx <= Math.min(width - 1, ix + 1); nx++) {
					int j = index(nx, nz);

					if (highest[j] == Double.POSITIVE_INFINITY) {
						highest[j] = Math.max(surface[j], highest[i]);
						open.push(j);
					}
				}
			}
		}

		return highest;
	}

	/**
	 * D8 steepest descent on the filled surface, falling back to the flood tree.
	 *
	 * <p>The fallback is not a detail. On a filled lake bottom every neighbour is at
	 * the same level, so steepest descent has nothing to choose and would leave the
	 * whole surface undrained. The flood tree always points toward the rim the flood
	 * arrived from, which is the way out, and it cannot contain a cycle because a cell
	 * is only ever parented to one already popped.
	 *
	 * @param outlet the same as for the flood. Water that gets there is gone
	 */
	public void route(final IntPredicate outlet) {
		for (int i = 0; i < size(); i++) {
			if (outlet.test(i)) {
				downstream[i] = -1;
			} else {
				route(i);
			}
		}
	}

	private void route(final int i) {
		int ix = cellX(i);
		int iz = cellZ(i);
		int best = -1;
		double bestSlope = 0.0;

		for (int n = 0; n < 8; n++) {
			int nx = ix + NEIGHBOUR_X[n];
			int nz = iz + NEIGHBOUR_Z[n];

			if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
				continue;
			}

			int j = index(nx, nz);
			double run = (n % 2 == 0) ? spacing : spacing * DIAGONAL;
			double slope = (filled[i] - filled[j]) / run;

			if (slope > bestSlope) {
				bestSlope = slope;
				best = j;
			}
		}

		downstream[i] = best >= 0 ? best : floodParent[i];
	}

	/**
	 * Turns hollows around, so that all water in each runs to its lowest cell and stays there.
	 *
	 * <p>Each is flooded again by itself, from that cell up. Smaller hollows inside it that the
	 * first flood had covered come out of this with a level of their own.
	 *
	 * @param hollows groups of cells that share a flooded level
	 * @param ranks   places in the order of the flood that hold all their cells, first to last
	 * @return those of these places whose water now ends in one of the hollows
	 */
	int[] drainInward(final List<int[]> hollows, final int[] ranks) {
		int[] owner = new int[size()];
		Arrays.fill(owner, -1);

		for (int h = 0; h < hollows.size(); h++) {
			for (int i : hollows.get(h)) {
				owner[i] = h;
			}
		}

		int[][] orders = new int[hollows.size()][];

		for (int h = 0; h < orders.length; h++) {
			orders[h] = floodFrom(lowest(hollows.get(h)), owner, h, hollows.get(h).length);

			for (int i : orders[h]) {
				route(i);
			}
		}

		// Water comes into a hollow from cells that left the heap after all of it, so its own
		// cells may trade places among themselves.
		int[] used = new int[orders.length];
		boolean[] inward = new boolean[size()];
		int[] kept = new int[ranks.length];
		int count = 0;

		for (int rank : ranks) {
			int h = owner[processOrder[rank]];

			if (h >= 0) {
				processOrder[rank] = orders[h][used[h]++];
			}

			int i = processOrder[rank];
			inward[i] = h >= 0 || downstream[i] >= 0 && inward[downstream[i]];

			if (inward[i]) {
				kept[count++] = rank;
			}
		}

		return Arrays.copyOf(kept, count);
	}

	/**
	 * Adds up the flow anew in whole basins only.
	 *
	 * @param ranks places in the order of the flood that hold every cell of these basins, first to last
	 */
	void accumulate(
			final IntToDoubleFunction gainAt, final IntToDoubleFunction retentionAt,
			final int[] ranks) {
		for (int rank : ranks) {
			accumulated[processOrder[rank]] = 0.0;
		}

		for (int k = ranks.length - 1; k >= 0; k--) {
			pass(processOrder[ranks[k]], gainAt, retentionAt, accumulated);
		}
	}

	private void pass(
			final int i, final IntToDoubleFunction gainAt,
			final IntToDoubleFunction retentionAt, final double[] totals) {
		double total = Math.max(0.0,
				totals[i] * retentionAt.applyAsDouble(i) + gainAt.applyAsDouble(i));
		totals[i] = total;
		int next = downstream[i];

		if (next >= 0) {
			totals[next] += total;
		}
	}

	/** The cell of a group with the lowest ground, the first of them where several are level. */
	int lowest(final int[] cells) {
		int lowest = cells[0];

		for (int i : cells) {
			if (surface[i] < surface[lowest]) {
				lowest = i;
			}
		}

		return lowest;
	}

	/** Floods the cells of one owner from one of them, and returns them in the order they were reached. */
	private int[] floodFrom(final int start, final int[] owner, final int own, final int count) {
		int[] order = new int[count];
		int reached = 0;
		MinHeap open = new MinHeap(filled, surface, count);
		// Marks a cell as reached, as the group's cells have no other numbering at hand.
		int marked = -2 - own;
		filled[start] = surface[start];
		floodParent[start] = -1;
		owner[start] = marked;
		open.push(start);

		while (!open.isEmpty()) {
			int i = open.pop();
			order[reached++] = i;
			int ix = cellX(i);
			int iz = cellZ(i);

			for (int n = 0; n < 8; n++) {
				int nx = ix + NEIGHBOUR_X[n];
				int nz = iz + NEIGHBOUR_Z[n];

				if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
					continue;
				}

				int j = index(nx, nz);

				if (owner[j] == own) {
					filled[j] = Math.max(surface[j], filled[i]);
					floodParent[j] = i;
					owner[j] = marked;
					open.push(j);
				}
			}
		}

		for (int i : order) {
			owner[i] = own;
		}

		return order;
	}

	/**
	 * Pushes flow downstream, gaining locally and losing along the way.
	 *
	 * <p>Two terms rather than one, because a cell does two different things to a
	 * river. It <b>adds</b> its own runoff, which is rainfall minus what evaporates
	 * before it can leave. That can be nearly nothing in a desert but is never
	 * negative: dry ground contributes no water, it does not consume the sky's.
	 *
	 * <p>It also <b>takes</b> from whatever is already passing through, because a
	 * channel crossing dry air loses water over its whole length. That is a
	 * multiplicative loss on the inherited total, not a subtraction from the local
	 * gain, and the distinction is what lets a river arrive large, cross a desert and
	 * die there. Subtracting a local term instead would let a small headwater go
	 * negative in the same air, which is not a thing that happens.
	 *
	 * @param gainAt      runoff produced by this cell, at or above zero
	 * @param retentionAt share of inherited flow surviving this cell, above 0 up to 1
	 */
	public void accumulate(final IntToDoubleFunction gainAt, final IntToDoubleFunction retentionAt) {
		gather(gainAt, retentionAt, accumulated);
	}

	/** The same, into an array of the caller's. */
	void gather(
			final IntToDoubleFunction gainAt, final IntToDoubleFunction retentionAt,
			final double[] totals) {
		Arrays.fill(totals, 0.0);

		// Reverse pop order is a valid topological order. Pop order is nondecreasing
		// in filled elevation, and every downstream link points to a cell strictly
		// lower or to a flood parent popped earlier, so a cell is always visited here
		// before the cell it drains into.
		for (int rank = size() - 1; rank >= 0; rank--) {
			pass(processOrder[rank], gainAt, retentionAt, totals);
		}
	}

	/** The cell where each cell's water ends up. */
	int[] mouths() {
		int[] mouth = new int[size()];

		// Pop order reaches a cell after the cell it drains into.
		for (int i : processOrder) {
			mouth[i] = downstream[i] < 0 ? i : mouth[downstream[i]];
		}

		return mouth;
	}

	/**
	 * A binary min-heap of cells, by filled level, then the height of the ground, then place.
	 *
	 * <p>Hand-rolled because {@code PriorityQueue} would box every entry, and this is
	 * pushed once per cell of a lattice of millions.
	 */
	private static final class MinHeap {
		/** Children of a node. More than two keep the heap flat, and its nodes close in memory. */
		private static final int BRANCHES = 4;

		private final double[] level;
		private final double[] ground;
		private int[] cells;

		/** The level of each cell held, kept beside it since looking it up is most of the work. */
		private double[] keys;

		private int count;

		/** @param most cells it can ever hold at once */
		MinHeap(final double[] level, final double[] ground, final int most) {
			this.level = level;
			this.ground = ground;
			int room = Math.min(most, 1 << 16);
			this.cells = new int[room];
			this.keys = new double[room];
		}

		boolean isEmpty() {
			return count == 0;
		}

		private boolean isBefore(final double keyA, final int a, final double keyB, final int b) {
			if (keyA != keyB) {
				return keyA < keyB;
			}

			return ground[a] != ground[b] ? ground[a] < ground[b] : a < b;
		}

		void push(final int cell) {
			if (count == cells.length) {
				cells = Arrays.copyOf(cells, 2 * count);
				keys = Arrays.copyOf(keys, 2 * count);
			}

			double key = level[cell];
			int i = count++;

			while (i > 0) {
				int parent = (i - 1) / BRANCHES;

				if (!isBefore(key, cell, keys[parent], cells[parent])) {
					break;
				}

				cells[i] = cells[parent];
				keys[i] = keys[parent];
				i = parent;
			}

			cells[i] = cell;
			keys[i] = key;
		}

		int pop() {
			int top = cells[0];
			int moved = cells[--count];
			double key = keys[count];
			int i = 0;

			while (BRANCHES * i + 1 < count) {
				int least = BRANCHES * i + 1;
				int last = Math.min(count, least + BRANCHES);

				for (int child = least + 1; child < last; child++) {
					if (isBefore(keys[child], cells[child], keys[least], cells[least])) {
						least = child;
					}
				}

				if (!isBefore(keys[least], cells[least], key, moved)) {
					break;
				}

				cells[i] = cells[least];
				keys[i] = keys[least];
				i = least;
			}

			cells[i] = moved;
			keys[i] = key;

			return top;
		}
	}
}
