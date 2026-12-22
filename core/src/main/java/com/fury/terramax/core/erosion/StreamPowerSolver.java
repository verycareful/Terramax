package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import java.util.Arrays;

/**
 * Raises the ground while streams cut it.
 *
 * <p>Streams cut in proportion to their slope and the square root of the area they drain
 * (Cordonnier et al. 2016). Each step solves every node from the already solved node it
 * drains to, which stays stable at any step length.
 */
final class StreamPowerSolver {
	/** No ground stands steeper than this, whatever its rock. */
	private static final double STEEPEST = 4.5;

	/** Share of its area a catchment still cuts with when it is too small for a stream. */
	private static final double HILLSIDE_AREA_SHARE = 0.02;

	/** Square blocks soil spreads over in one unit of time. */
	private static final double CREEP_RATE = 2_500.0;

	/** Largest share of a difference moved in one pass; above 0.25 the passes overshoot. */
	private static final double CREEP_LIMIT = 0.2;

	private static final int CREEP_PASSES = 5;

	/** Below this the rounding is too weak to see. */
	private static final double CREEP_MIN = 0.01;

	/** Blocks from one hard layer to the next. */
	private static final double LAYER_THICKNESS = 85.0;

	/** Slope limits in soft and hard layers, as a multiple of the rock's own. */
	private static final double SOFT_LAYER = 0.6;
	private static final double HARD_LAYER = 5.0;

	private final ErosionGrid grid;
	private final Ground ground;
	private final double[] heights;
	private final int size;

	/** Water level of the flood, which stands above the ground in a pit. */
	private final double[] filled;
	private final double[] area;

	/** The node each node drains to, -1 for an outlet, and the distance to it. */
	private final int[] downstream;
	private final double[] run;

	/** Nodes from the outlets upward: each comes after the node it drains to. */
	private final int[] order;
	private final boolean[] reached;
	private final FloodQueue queue;

	StreamPowerSolver(final ErosionGrid grid, final Ground ground) {
		int nodes = grid.nodes();
		this.grid = grid;
		this.ground = ground;
		this.heights = grid.heights;
		this.size = grid.size;
		this.filled = new double[nodes];
		this.area = new double[nodes];
		this.downstream = new int[nodes];
		this.run = new double[nodes];
		this.order = new int[nodes];
		this.reached = new boolean[nodes];
		this.queue = new FloodQueue(nodes);
	}

	void run(final int steps, final double dt) {
		for (int step = 0; step < steps; step++) {
			routeWater();
			gatherWater();
			raiseAndCut(dt);
			creep(dt);
		}
	}

	/** Floods the grid from its outlets, which finds every node's way down and the order. */
	private void routeWater() {
		Arrays.fill(reached, false);
		queue.clear();
		int done = 0;

		for (int c = 0; c < heights.length; c++) {
			if (ground.outlet[c]) {
				reach(c, heights[c], -1);
			}
		}

		while (!queue.isEmpty()) {
			int c = queue.pop();
			order[done++] = c;

			if (!ground.outlet[c]) {
				chooseWayDown(c);
			}

			int i = c % size;
			int j = c / size;

			for (int k = 0; k < Neighbours.COUNT; k++) {
				int a = i + Neighbours.DX[k];
				int b = j + Neighbours.DZ[k];

				if (a < 0 || b < 0 || a >= size || b >= size) {
					continue;
				}

				int next = b * size + a;

				if (!reached[next]) {
					reach(next, Math.max(heights[next], filled[c]), c);
				}
			}
		}
	}

	private void reach(final int c, final double level, final int from) {
		reached[c] = true;
		filled[c] = level;
		downstream[c] = from;
		queue.push(level, c);
	}

	/**
	 * The steepest way down, or the way the flood came in where the ground is a pit.
	 *
	 * <p>Needs no bounds check: the edge of the grid is all outlets.
	 */
	private void chooseWayDown(final int c) {
		double steepest = 0.0;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			int next = c + Neighbours.DZ[k] * size + Neighbours.DX[k];

			if (!reached[next] || filled[next] >= filled[c]) {
				continue;
			}

			double slope = (filled[c] - filled[next]) / grid.distance(c, next);

			if (slope > steepest) {
				steepest = slope;
				downstream[c] = next;
			}
		}

		run[c] = grid.distance(c, downstream[c]);
	}

	private void gatherWater() {
		Arrays.fill(area, grid.cell * grid.cell);

		for (int q = order.length - 1; q >= 0; q--) {
			int c = order[q];

			if (downstream[c] >= 0) {
				area[downstream[c]] += area[c];
			}
		}
	}

	private void raiseAndCut(final double dt) {
		for (int c : order) {
			if (downstream[c] < 0) {
				continue;
			}

			double below = heights[downstream[c]];
			double cutting = Math.max(area[c] * HILLSIDE_AREA_SHARE, area[c] - ground.headArea[c]);
			double pull = ground.streamPower[c] * Math.sqrt(cutting) * dt / run[c];
			double cut = (heights[c] + ground.raise[c] * dt + pull * below) / (1.0 + pull);
			double slope = Math.min(STEEPEST, ground.maxSlope[c] * layerStrength(c, below));

			heights[c] = Math.max(ground.floor[c], Math.min(cut, below + slope * run[c]));
		}
	}

	/** Level hard layers stand as cliffs between slopes of soft rock. */
	private double layerStrength(final int c, final double height) {
		if (ground.cliffs[c] == 0.0) {
			return 1.0;
		}

		// Three waves of unrelated length, so layers differ in thickness and spacing.
		double t = (height + ground.layerShift[c]) / LAYER_THICKNESS;
		double hardness = Math.sin(6.28 * t) + 0.8 * Math.sin(6.28 * t * 0.37 + 1.0)
				+ 0.5 * Math.sin(6.28 * t * 2.3 + 2.0);

		return lerp(1.0, lerp(SOFT_LAYER, HARD_LAYER, smoothstep((hardness - 0.45) / 0.5)),
				ground.cliffs[c]);
	}

	/** Soil moves downhill and rounds the ground. */
	private void creep(final double dt) {
		double share = CREEP_RATE * dt / (grid.cell * grid.cell);
		int passes = (int) Math.min(CREEP_PASSES, Math.ceil(share / CREEP_LIMIT));
		double each = Math.min(CREEP_LIMIT, share / passes);
		double[] before = filled;

		for (int pass = 0; pass < passes; pass++) {
			System.arraycopy(heights, 0, before, 0, before.length);

			for (int j = 1; j < size - 1; j++) {
				for (int c = j * size + 1; c < (j + 1) * size - 1; c++) {
					if (ground.outlet[c] || ground.creep[c] < CREEP_MIN) {
						continue;
					}

					heights[c] += each * ground.creep[c] * (before[c - 1] + before[c + 1]
							+ before[c - size] + before[c + size] - 4.0 * before[c]);
				}
			}
		}
	}
}
