// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import java.util.Arrays;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/**
 * Breaks up rock and lets the loose part slide, settle and grow over.
 *
 * <p>Runs on ground that already has its shape. In each step bare rock breaks up, the loose
 * part follows the water downhill until the ground is gentle enough to hold it, and heaps
 * spread sideways into cones. What reaches a river or the sea is carried off.
 *
 * <p>Slope, climate and rock decide together how much stays. Roots hold soil on steep wet
 * hillsides, rare storms strip bare desert slopes, and hard rock stays exposed. The result does
 * not depend on how many threads there are.
 */
final class DebrisStage {
	/** Rain at which ground is fully dry, and the rise from there to fully wet. */
	private static final double DRY_RAIN = 0.001;
	private static final double WET_RAIN_RANGE = 0.02;

	/** Wetness at which plants grow everywhere, and that at which no ground counts as desert. */
	private static final double ROOTED_WETNESS = 0.4;
	private static final double DESERT_WETNESS = 0.25;

	/** Coldest ground with roots in it, and the rise from there to fully rooted, in degrees C. */
	private static final double ROOTS_FROM = -2.0;
	private static final double ROOTS_RANGE = 8.0;

	/** Warmth at which dry ground is wholly desert. Cold dry ground is held by frost. */
	private static final double DESERT_WARMTH = 12.0;

	/** Soaked soil slips: wetness from which it does, the rise to fully soaked, and the loss. */
	private static final double SOAKED_FROM = 0.7;
	private static final double SOAKED_RANGE = 0.3;
	private static final double SOAKED_LOSS = 0.12;

	/** Where frost breaks the most rock, and how far from it the effect reaches, in degrees C. */
	private static final double FROST_PEAK = -4.0;
	private static final double FROST_REACH = 7.0;
	private static final double ROT_WARMTH = 25.0;

	/** How fast rock breaks at any climate, by frost, and by damp warmth. */
	private static final double BREAK_ALWAYS = 0.35;
	private static final double BREAK_FROST = 0.9;
	private static final double BREAK_ROT = 0.8;

	/** Depth of loose ground that shields the rock under it, in blocks. */
	private static final double SHIELD_DEPTH = 2.5;

	/** Rock that can stand this steep starts to count as hard, and the rise to fully hard. */
	private static final double HARD_FROM = 1.5;
	private static final double HARD_RANGE = 1.8;
	private static final double HARD_BREAKING = 0.12;
	private static final double HARD_GRIP = 0.35;

	/** Slopes soil without roots rests at. */
	private static final double BARE_SOIL_SLOPE = 0.75;
	private static final double DESERT_SOIL_SLOPE = 0.5;

	/** Slopes fallen rubble comes to rest at. */
	private static final double RUBBLE_SLOPE = 0.85;
	private static final double DESERT_RUBBLE_SLOPE = 0.7;

	/** Thickness that clings to steeper ground, in blocks, without roots and with. */
	private static final double LEAST_GRIP = 0.5;
	private static final double ROOTED_GRIP = 1.6;

	/** Share of the roots' grip that ground outside deserts has without any. */
	private static final double ROOTLESS_SHARE = 0.45;

	/** How gradually the cover thins on steeper ground, as a share of the slope it rests at. */
	private static final double BARE_THINNING = 0.35;
	private static final double ROOTED_THINNING = 0.7;

	/** Blocks of stream, its width times its slope, that carry loose ground off. */
	private static final double STREAM_STRENGTH = 90.0;
	private static final double DRY_STREAM = 0.4;
	private static final double WET_STREAM = 1.3;

	/** Share of the room for arriving rubble that one step fills, so that no node towers up. */
	private static final double FILL_SHARE = 0.5;

	/** Blocks that rubble rolls on over level ground before most of it has stopped. */
	private static final double RUN_OUT = 12.0;

	/** Share of settled rubble that plants take over in one step. */
	private static final double OVERGROWN_SHARE = 0.5;

	/** Rubble passing through, in blocks, that keeps plants from taking hold. */
	private static final double BURYING = 40.0;

	/** Share of the largest excess that a heap gives away in one pass; half would only swap it. */
	private static final double SPREAD_SHARE = 0.45;

	private static final double NOTHING = 1e-9;

	/** Thickness of the loose ground at each node. */
	final double[] loose;

	/** Share of it that fell there and is not overgrown. */
	final double[] fallen;

	private final ErosionGrid grid;
	private final Ground ground;
	private final ErosionSettings.Debris settings;
	private final int size;
	private final double[] heights;
	private final double[] rock;
	private final double[] moving;
	private final double[] area;
	private final double[] scratch;

	/** Rubble a node gives away for each block of excess. */
	private final double[] giving;

	/** Slope each node rests at while heaps spread. */
	private final double[] rests;

	/** The next {@link #fallen}, kept apart because neighbours still read the present one. */
	private final double[] nextFallen;
	private final WaterRouting routing;

	private final float[] roots;
	private final float[] desert;
	private final float[] breaking;
	private final float[] soilSlope;
	private final float[] grip;
	private final float[] streams;

	/** @param rain as {@code Moisture} gives it */
	record Weather(double temperature, double rain) {
	}

	/** The weather at a node. */
	@FunctionalInterface
	interface Climate {
		Weather at(int node);
	}

	DebrisStage(final ErosionGrid grid, final Ground ground, final ErosionSettings.Debris settings) {
		int nodes = grid.nodes();
		this.grid = grid;
		this.ground = ground;
		this.settings = settings;
		this.size = grid.size;
		this.heights = grid.heights;
		this.rock = heights.clone();
		this.loose = new double[nodes];
		this.fallen = new double[nodes];
		this.moving = new double[nodes];
		this.area = new double[nodes];
		this.scratch = new double[nodes];
		this.giving = new double[nodes];
		this.rests = new double[nodes];
		this.nextFallen = new double[nodes];
		this.routing = new WaterRouting(grid, ground.outlet, scratch);
		this.roots = new float[nodes];
		this.desert = new float[nodes];
		this.breaking = new float[nodes];
		this.soilSlope = new float[nodes];
		this.grip = new float[nodes];
		this.streams = new float[nodes];
	}

	/**
	 * Changes the grid's heights to the top of the loose ground.
	 *
	 * @param afterStep told how many steps are done, while the heights stand still
	 */
	void run(final Climate climate, final IntConsumer afterStep) {
		forEachFreeNode(c -> describe(c, climate.at(c)));

		for (int step = 0; step < settings.steps(); step++) {
			routing.update();
			forEachFreeNode(this::breakUp);
			Arrays.parallelSetAll(area, c -> grid.cell * grid.cell);
			Arrays.parallelSetAll(moving, c -> 0.0);
			routing.forEachCatchment(catchment -> catchment.downstream(this::slide));
			forEachFreeNode(this::overgrow);
			forEachFreeNode(this::level);

			for (int pass = 0; pass < settings.spreads(); pass++) {
				spread();
			}

			afterStep.accept(step + 1);
		}
	}

	/** Every node whose height is not given. The edge of the grid never is one. */
	private void forEachFreeNode(final IntConsumer node) {
		IntStream.range(0, size).parallel().forEach(j -> {
			for (int c = j * size; c < (j + 1) * size; c++) {
				if (!ground.outlet[c]) {
					node.accept(c);
				}
			}
		});
	}

	private void describe(final int c, final Weather weather) {
		double warmth = weather.temperature();
		double wet = smoothstep((weather.rain() - DRY_RAIN) / WET_RAIN_RANGE);
		double hard = smoothstep((ground.steepest(c, heights[c]) - HARD_FROM) / HARD_RANGE);
		double rooted = smoothstep((warmth - ROOTS_FROM) / ROOTS_RANGE)
				* smoothstep(wet / ROOTED_WETNESS);
		double dry = (1.0 - smoothstep(wet / DESERT_WETNESS)) * smoothstep(warmth / DESERT_WARMTH);
		double fromFrost = (warmth - FROST_PEAK) / FROST_REACH;
		double soaked = smoothstep((wet - SOAKED_FROM) / SOAKED_RANGE);

		roots[c] = (float) rooted;
		desert[c] = (float) dry;
		breaking[c] = (float) (settings.breaking() / settings.steps()
				* (BREAK_ALWAYS + BREAK_FROST * Math.exp(-fromFrost * fromFrost)
						+ BREAK_ROT * wet * smoothstep(warmth / ROT_WARMTH))
				* lerp(1.0, HARD_BREAKING, hard));
		soilSlope[c] = (float) lerp(lerp(BARE_SOIL_SLOPE, DESERT_SOIL_SLOPE, dry),
				settings.rootedSlope(), rooted * (1.0 - SOAKED_LOSS * soaked));
		grip[c] = (float) (lerp(LEAST_GRIP, ROOTED_GRIP,
				Math.max(rooted, ROOTLESS_SHARE * (1.0 - dry))) * lerp(1.0, HARD_GRIP, hard));
		streams[c] = (float) (lerp(DRY_STREAM, WET_STREAM, wet) / STREAM_STRENGTH);
	}

	private void breakUp(final int c) {
		double broken = breaking[c] * Math.exp(-loose[c] / SHIELD_DEPTH);
		rock[c] -= broken;
		loose[c] += broken;
	}

	private double rubbleSlope(final int c) {
		return lerp(RUBBLE_SLOPE, DESERT_RUBBLE_SLOPE, desert[c]);
	}

	/** Slope at which the mix of soil and rubble here rests. */
	private double restSlope(final int c) {
		return lerp(soilSlope[c], rubbleSlope(c), fallen[c]);
	}

	/** Thickness that stays where the ground is steeper than it rests at, by this much. */
	private double clinging(final int c, final double excess, final double rest) {
		return grip[c] * Math.exp(-Math.max(0.0, excess)
				/ (lerp(BARE_THINNING, ROOTED_THINNING, roots[c]) * rest));
	}

	/** Moves loose ground down one catchment, from its ridges to its outlets. */
	private void slide(final NodeList order) {
		for (int q = order.size() - 1; q >= 0; q--) {
			int c = order.get(q);
			int down = routing.downstream[c];
			moving[down] += settle(c, heights[down], routing.run[c]);
			area[down] += area[c];
		}
	}

	/** Leaves what a node can hold, and returns what moves on. */
	private double settle(final int c, final double below, final double run) {
		double rest = restSlope(c);
		double clings = clinging(c, (rock[c] - below) / run - rest, rest);
		double stream = streams[c] * Math.sqrt(area[c]) * Math.max(0.0, heights[c] - below) / run;
		double unwashed = Math.exp(-stream * stream);
		double holds = Math.max(below + rest * run - rock[c], clings) * unwashed;
		double takes = Math.max(below + rubbleSlope(c) * run - rock[c], clings) * unwashed;

		double stays = Math.min(loose[c], holds);
		double arrives = Math.min(moving[c], Math.max(0.0, takes - loose[c]) * FILL_SHARE);
		double leaves = loose[c] - stays
				+ (moving[c] - arrives) * rollingOn((rock[c] - below) / run / rubbleSlope(c), run);
		fallen[c] = fallenShare(stays, fallen[c], arrives);
		loose[c] = stays + arrives;

		return leaves;
	}

	/**
	 * Share of the passing rubble that rolls on past a node. What stops where there is no more room
	 * for it breaks down, and the water takes it.
	 *
	 * @param steepness slope of the rock as a share of the one rubble rests at
	 */
	private static double rollingOn(final double steepness, final double run) {
		return Math.exp(-run / RUN_OUT * Math.clamp(1.0 - steepness, 0.0, 1.0));
	}

	/** Share of fallen rubble once more of it lands on what is there. */
	private static double fallenShare(
			final double there, final double share, final double landing) {
		double all = there + landing;

		return all > NOTHING ? (there * share + landing) / all : 0.0;
	}

	/** Plants take hold of rubble unless more keeps coming down. */
	private void overgrow(final int c) {
		fallen[c] *= 1.0 - OVERGROWN_SHARE * roots[c] * Math.exp(-moving[c] / BURYING);
	}

	/** Puts the surface on top of the loose ground, never under what rivers and lakes allow. */
	private void level(final int c) {
		rock[c] = Math.max(rock[c], ground.floor[c] - loose[c]);
		heights[c] = rock[c] + loose[c];
	}

	/** Lets heaps steeper than they rest fall to every lower side. */
	private void spread() {
		forEachFreeNode(c -> {
			rests[c] = restSlope(c);
			giving[c] = givenPerBlock(c, rests[c]);
		});
		forEachFreeNode(this::exchange);
		forEachFreeNode(c -> {
			loose[c] = scratch[c];
			fallen[c] = nextFallen[c];
		});
		forEachFreeNode(this::level);
	}

	private int neighbour(final int c, final int k) {
		return c + Neighbours.DZ[k] * size + Neighbours.DX[k];
	}

	/** Blocks by which a node stands above where its ground would rest against a neighbour. */
	private double excess(final int from, final int to, final int k, final double rest) {
		return Math.max(0.0,
				heights[from] - heights[to] - rest * Neighbours.LENGTH[k] * grid.cell);
	}

	private double givenPerBlock(final int c, final double rest) {
		if (loose[c] <= 0.0) {
			return 0.0;
		}

		double sum = 0.0;
		double most = 0.0;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			double over = excess(c, neighbour(c, k), k, rest);
			sum += over;
			most = Math.max(most, over);
		}

		if (sum == 0.0) {
			return 0.0;
		}

		double free = Math.max(0.0, loose[c] - clinging(c, most / grid.cell, rest));

		return Math.min(free, most * SPREAD_SHARE) / sum;
	}

	private void exchange(final int c) {
		double rest = rests[c];
		double gained = 0.0;
		double lost = 0.0;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			int next = neighbour(c, k);

			if (giving[c] > 0.0) {
				lost += giving[c] * excess(c, next, k, rest);
			}

			if (giving[next] > 0.0) {
				gained += giving[next] * excess(next, c, k, rests[next]);
			}
		}

		double left = Math.max(0.0, loose[c] - lost);
		scratch[c] = left + gained;
		nextFallen[c] = fallenShare(left, fallen[c], gained);
	}
}
