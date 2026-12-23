package com.fury.terramax.core.fluvial;

import java.util.Arrays;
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

	/** The ground at every cell, row by row, for the caller to fill in. */
	double[] surface() {
		return surface;
	}

	/**
	 * Priority-flood, after Barnes, Lehman and Mulla.
	 *
	 * <p>Cells at or below {@code baseLevel}, and cells on the lattice edge, are open:
	 * water leaves there and nothing pools behind them. Everything else is raised to
	 * the level of the lowest rim it sits behind, which is by definition its spill
	 * elevation, so a depression comes out of this already knowing where it would
	 * overflow.
	 */
	public void floodFill(final double baseLevel) {
		boolean[] seen = new boolean[size()];
		MinHeap open = new MinHeap(filled, surface);

		for (int i = 0; i < size(); i++) {
			int ix = cellX(i);
			int iz = cellZ(i);
			boolean edge = ix == 0 || iz == 0 || ix == width - 1 || iz == depth - 1;

			if (edge || surface[i] <= baseLevel) {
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
	 * D8 steepest descent on the filled surface, falling back to the flood tree.
	 *
	 * <p>The fallback is not a detail. On a filled lake bottom every neighbour is at
	 * the same level, so steepest descent has nothing to choose and would leave the
	 * whole surface undrained. The flood tree always points toward the rim the flood
	 * arrived from, which is the way out, and it cannot contain a cycle because a cell
	 * is only ever parented to one already popped.
	 */
	public void route() {
		for (int i = 0; i < size(); i++) {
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
			int i = processOrder[rank];
			double total = Math.max(0.0,
					totals[i] * retentionAt.applyAsDouble(i) + gainAt.applyAsDouble(i));
			totals[i] = total;

			int next = downstream[i];

			if (next >= 0) {
				totals[next] += total;
			}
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
	 * pushed once per cell of a lattice of a hundred thousand.
	 */
	private static final class MinHeap {
		private final double[] level;
		private final double[] ground;
		private final int[] cells;

		private int count;

		MinHeap(final double[] level, final double[] ground) {
			this.level = level;
			this.ground = ground;
			this.cells = new int[level.length];
		}

		boolean isEmpty() {
			return count == 0;
		}

		private boolean isBefore(final int a, final int b) {
			if (level[a] != level[b]) {
				return level[a] < level[b];
			}

			return ground[a] != ground[b] ? ground[a] < ground[b] : a < b;
		}

		void push(final int cell) {
			int i = count++;

			while (i > 0 && isBefore(cell, cells[(i - 1) >>> 1])) {
				cells[i] = cells[(i - 1) >>> 1];
				i = (i - 1) >>> 1;
			}

			cells[i] = cell;
		}

		int pop() {
			int top = cells[0];
			int moved = cells[--count];
			int i = 0;

			while (2 * i + 1 < count) {
				int child = 2 * i + 1;

				if (child + 1 < count && isBefore(cells[child + 1], cells[child])) {
					child++;
				}

				if (!isBefore(cells[child], moved)) {
					break;
				}

				cells[i] = cells[child];
				i = child;
			}

			cells[i] = moved;

			return top;
		}
	}
}
