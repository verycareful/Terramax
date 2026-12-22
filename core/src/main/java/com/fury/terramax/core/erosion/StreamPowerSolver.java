package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/**
 * Raises the ground while streams cut it.
 *
 * <p>Streams cut in proportion to their slope and the square root of the area they drain
 * (Cordonnier et al. 2016). Each step solves every node from the already solved node it
 * drains to, which stays stable at any step length. Catchments are solved side by side, and
 * the result does not depend on how many threads there are.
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

	private final double[] scratch;
	private final double[] area;
	private final WaterRouting routing;

	StreamPowerSolver(final ErosionGrid grid, final Ground ground) {
		int nodes = grid.nodes();
		this.grid = grid;
		this.ground = ground;
		this.heights = grid.heights;
		this.size = grid.size;
		this.scratch = new double[nodes];
		this.area = new double[nodes];
		this.routing = new WaterRouting(grid, ground.outlet, scratch);
	}

	void run(final int steps, final double dt) {
		for (int step = 0; step < steps; step++) {
			routing.update();
			wear(dt);
			creep(dt);
		}
	}

	/** Adds up the water from the springs down, then cuts from the outlets up. */
	private void wear(final double dt) {
		IntStream.range(0, routing.blockCount()).parallel().forEach(b -> {
			gatherWater(routing.block(b));
			raiseAndCut(routing.block(b), dt);
		});
	}

	private void gatherWater(final NodeList order) {
		for (int q = 0; q < order.size(); q++) {
			area[order.get(q)] = grid.cell * grid.cell;
		}

		for (int q = order.size() - 1; q >= 0; q--) {
			int c = order.get(q);
			area[routing.downstream[c]] += area[c];
		}
	}

	private void raiseAndCut(final NodeList order, final double dt) {
		for (int q = 0; q < order.size(); q++) {
			int c = order.get(q);
			double run = routing.run[c];
			double below = heights[routing.downstream[c]];
			double cutting = Math.max(area[c] * HILLSIDE_AREA_SHARE, area[c] - ground.headArea[c]);
			double pull = ground.streamPower[c] * Math.sqrt(cutting) * dt / run;
			double cut = (heights[c] + ground.raise[c] * dt + pull * below) / (1.0 + pull);
			double slope = Math.min(STEEPEST, ground.maxSlope[c] * layerStrength(c, below));

			heights[c] = Math.max(ground.floor[c], Math.min(cut, below + slope * run));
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

		for (int pass = 0; pass < passes; pass++) {
			forEachRow(j -> System.arraycopy(heights, j * size, scratch, j * size, size));
			forEachRow(j -> creepRow(j, each));
		}
	}

	private void forEachRow(final IntConsumer row) {
		IntStream.range(0, size).parallel().forEach(row);
	}

	private void creepRow(final int j, final double each) {
		if (j == 0 || j == size - 1) {
			return;
		}

		double[] before = scratch;

		for (int c = j * size + 1; c < (j + 1) * size - 1; c++) {
			if (ground.outlet[c] || ground.creep[c] < CREEP_MIN) {
				continue;
			}

			heights[c] += each * ground.creep[c] * (before[c - 1] + before[c + 1]
					+ before[c - size] + before[c + size] - 4.0 * before[c]);
		}
	}
}
