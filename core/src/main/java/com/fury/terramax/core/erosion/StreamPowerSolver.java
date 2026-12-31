// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.Arrays;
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

	/** Share of the height its crust carries by which ground can overshoot it. */
	private static final double OVERSHOOT = 0.25;

	/** Added to the overshoot, so that ground carried at the sea's height still rises. */
	private static final double LEAST_OVERSHOOT = 20.0;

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

	/** @param afterStep told how many steps are done, while the heights stand still */
	void run(final int steps, final double dt, final IntConsumer afterStep) {
		for (int step = 0; step < steps; step++) {
			routing.update();
			wear(dt);
			creep(dt);
			afterStep.accept(step + 1);
		}
	}

	/** Adds up the water from the springs down, then cuts from the outlets up. */
	private void wear(final double dt) {
		Arrays.parallelSetAll(area, c -> grid.cell * grid.cell);
		routing.forEachCatchment(catchment -> {
			catchment.downstream(this::gatherWater);
			catchment.upstream(order -> raiseAndCut(order, dt));
		});
	}

	private void gatherWater(final NodeList order) {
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
			double pull = ground.streamPower[c] * ground.rocks.at(c, heights[c]).erodibility()
					* Math.sqrt(cutting) * dt / run;
			double raised = heights[c] + ground.raise[c] * lift(c) * dt;
			double cut = (raised + pull * below) / (1.0 + pull);
			double slope = Math.min(STEEPEST, ground.steepest(c, below));

			heights[c] = Math.max(ground.floor[c],
					Math.min(ground.ceiling[c], Math.min(cut, below + slope * run)));
		}
	}

	/**
	 * Share of its uplift a node still gets, below 0 where it sinks.
	 *
	 * <p>Crust floats: a range rises only as far as the thick crust under it can carry, and
	 * one that stands higher sinks back.
	 */
	private double lift(final int c) {
		double carried = ground.carried[c];

		return Math.clamp(((1.0 + OVERSHOOT) * carried - heights[c])
				/ (OVERSHOOT * carried + LEAST_OVERSHOOT), -1.0, 1.0);
	}

	/** Soil moves downhill and rounds the ground. */
	private void creep(final double dt) {
		double share = CREEP_RATE * dt / (grid.cell * grid.cell);
		int passes = (int) Math.min(CREEP_PASSES, Math.ceil(share / CREEP_LIMIT));
		double each = Math.min(CREEP_LIMIT, share / passes);

		for (int pass = 0; pass < passes; pass++) {
			double[] before = pass % 2 == 0 ? heights : scratch;
			double[] after = pass % 2 == 0 ? scratch : heights;
			forEachRow(j -> creepRow(j, each, before, after));
		}

		if (passes % 2 == 1) {
			forEachRow(j -> System.arraycopy(scratch, j * size, heights, j * size, size));
		}
	}

	private void forEachRow(final IntConsumer row) {
		IntStream.range(0, size).parallel().forEach(row);
	}

	private void creepRow(
			final int j, final double each, final double[] before, final double[] after) {
		int first = j * size;
		int last = first + size - 1;

		if (j == 0 || j == size - 1) {
			System.arraycopy(before, first, after, first, size);

			return;
		}

		double[] creep = ground.creep;
		after[first] = before[first];
		after[last] = before[last];

		for (int c = first + 1; c < last; c++) {
			after[c] = before[c] + each * creep[c] * (before[c - 1] + before[c + 1]
					+ before[c - size] + before[c + size] - 4.0 * before[c]);
		}
	}
}
