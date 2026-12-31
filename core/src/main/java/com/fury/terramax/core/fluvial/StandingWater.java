// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/**
 * What each hollow of a routed lattice holds: a lake that overflows, one that never fills, or
 * a dry floor.
 *
 * <p><b>Climate decides whether a basin spills, not topography alone.</b> Filling
 * every depression to its rim would put brimming lakes in deserts wherever the
 * ground happens to dip, and would make endorheic basins rare and accidental. On
 * Earth they are common precisely because arid interiors are arid: the Caspian is
 * closed because more water leaves its surface than arrives, not because its rim
 * is unusually high.
 *
 * <p>A basin whose floor lies below the sea is no different. No river cuts its sill lower than the
 * sea, so with enough water it fills to that level at least, and the river runs on. With less it
 * closes, and what water it has may stand below the sea. A lake that drains into such a basin has
 * its sill cut toward the level of the basin instead.
 *
 * <p>The lattice comes out changed: in a closed basin all water runs to the floor.
 */
final class StandingWater {
	/** Blocks of sediment on the floor of any closed basin. */
	private static final double LEAST_SEDIMENT = 1.0;

	/** Stands for no level floor. */
	static final float NO_FLAT = Float.NEGATIVE_INFINITY;

	private static final double SEA_LEVEL = 0.0;

	private static final int LOSS_PASSES = 2;

	/** Blocks that a lake stands under a gap in its rim, as {@link LakeShore} has it. */
	private static final double UNDER_GAP = 0.5;

	private final FlowLattice flow;
	private final Air air;
	private final IntToDoubleFunction gain;
	private final IntToDoubleFunction retention;
	private final Sea sea;
	private final DrainageSettings settings;
	private final LakeSettings lakes;

	/** Size of a cell beside the square that flows are counted in. */
	private final double cellShare;

	private final float[] level;
	private final float[] flat;

	/** What a lake loses to the air, taken from the river where it leaves. */
	private final float[] taken;
	private final boolean[] terminal;
	private final boolean[] playa;

	private final List<Closed> closedBasins = new ArrayList<>();
	private final List<Held> heldBySea = new ArrayList<>();

	/**
	 * A lake that overflows, with a sill that would lie below the sea if nothing kept it there.
	 *
	 * @param worn how low its water would have cut the sill
	 */
	private record Held(int[] cells, double floor, double worn) {
	}

	/**
	 * A closed basin, by its floor.
	 *
	 * @param beyond the cell its water would run to if there were enough to fill it, or -1
	 */
	record Closed(int floor, int beyond) {
	}

	/** @param inflow water that reaches the hollow, and what each cell under water loses */
	private record Basin(int[] cells, double floor, double inflow, double loss, double highest) {
	}

	/**
	 * @param flow      a routed lattice
	 * @param gain      runoff of a cell
	 * @param retention share of a river's water that gets through a cell
	 * @param sea       which of the ground under its level is sea
	 */
	StandingWater(
			final FlowLattice flow, final Air air, final IntToDoubleFunction gain,
			final IntToDoubleFunction retention, final DrainageSettings settings,
			final Sea sea) {
		this.flow = flow;
		this.air = air;
		this.taken = new float[flow.size()];
		this.gain = i -> gain.applyAsDouble(i) - taken[i];
		this.retention = retention;
		this.sea = sea;
		this.settings = settings;
		this.lakes = settings.lakes();
		this.cellShare = settings.cellShare();

		int size = flow.size();
		this.level = new float[size];
		this.terminal = new boolean[size];
		this.playa = new boolean[size];
		this.flat = new float[size];
		Arrays.fill(level, Float.NEGATIVE_INFINITY);
		Arrays.fill(flat, NO_FLAT);

		resolve();
	}

	/** Runoff of a cell, less what the lake that overflows there has lost. */
	double gain(final int i) {
		return gain.applyAsDouble(i);
	}

	/** Water level over a cell in whole blocks, or {@link DrainageSample#NO_LAKE}. */
	double level(final int i) {
		return level[i];
	}

	/** True under a lake that never reaches its rim. */
	boolean isTerminal(final int i) {
		return terminal[i];
	}

	/** True on the floor of a closed basin that dried out. */
	boolean isPlaya(final int i) {
		return playa[i];
	}

	/** Height that sediment has levelled a cell of a closed basin to, under water or not, or {@link #NO_FLAT}. */
	double flat(final int i) {
		return flat[i];
	}

	/** True on the bed of the sea that rivers grade to. */
	boolean isDrowned(final int i) {
		return sea.holds(i) && flow.surface(i) <= settings.baseLevelY();
	}

	/**
	 * Where water comes to rest that ends up in a cell: the level of the sea, or in a closed
	 * basin that of its lake or dry floor.
	 *
	 * @param mouth the cell where the water ends up
	 */
	double restLevel(final int mouth) {
		return flat[mouth] == NO_FLAT ? SEA_LEVEL : Math.max(level[mouth], flat[mouth]);
	}

	/**
	 * True where a river ends: at sea, on the floor of a basin, or in a lake that never fills. There
	 * it runs on over the bed until the lake is as deep as the river.
	 */
	boolean isEnd(final int i) {
		return flow.downstream(i) < 0 || playa[i] || isDrowned(i)
				|| terminal[i] && level[i] - flow.surface(i) >= RiverSize.depth(flow.accumulated(i));
	}

	/**
	 * Works out all hollows, then those that show inside the closed ones once these drain
	 * inward, and so on. Whether a hollow spills depends on the water reaching it, so the flow
	 * is added up anew each time, in the basins just closed.
	 */
	private void resolve() {
		List<int[]> open = Hollows.of(flow);
		int[] ranks = IntStream.range(0, flow.size()).toArray();
		flow.accumulate(gain, retention);

		// What one lake loses is missing in the next, so the losses are worked out a few times over.
		for (int pass = 0; pass < LOSS_PASSES; pass++) {
			open.forEach(this::settle);
			heldBySea.clear();
			flow.accumulate(gain, retention);
		}

		while (true) {
			List<Basin> closed = new ArrayList<>();

			for (int[] hollow : open) {
				Basin basin = settle(hollow);

				if (basin != null) {
					closed.add(basin);
				}
			}

			if (closed.isEmpty()) {
				break;
			}

			closed.forEach(basin -> closedBasins.add(
					new Closed(flow.lowest(basin.cells), beyond(basin.cells))));
			ranks = flow.drainInward(closed.stream().map(Basin::cells).toList(), ranks);
			flow.accumulate(gain, retention, ranks);
			closed.forEach(this::settleClosed);
			open = Hollows.of(flow, closed.stream().map(Basin::cells)
					.flatMapToInt(Arrays::stream)
					.filter(i -> level[i] < flow.filled(i) && flat[i] < flow.filled(i)).toArray());
		}

		lowerIntoBasins();

		// Below a closed basin there is less water than was counted on.
		flow.accumulate(gain, retention);
	}

	List<Closed> closedBasins() {
		return closedBasins;
	}

	private int beyond(final int[] hollow) {
		for (int i : hollow) {
			int next = flow.downstream(i);

			// The rim is no part of the hollow, and it alone stands at the level of the flood.
			if (next >= 0 && !flow.submerged(next)) {
				return next;
			}
		}

		return -1;
	}

	/**
	 * Fills a hollow whose lake overflows, or finds that it is closed.
	 *
	 * <p>Water that leaves wears the sill down, and once that has cut below the floor nothing is
	 * left to fill.
	 *
	 * <p>A lake evaporates at the <b>potential</b> rate, not the Turc-Pike rate the land
	 * around it uses. That difference is the point: open water has an unlimited supply
	 * to evaporate from, which is why a lake in a desert loses so much more than the
	 * desert beside it.
	 *
	 * @return the hollow if no water leaves it, or else null
	 */
	private Basin settle(final int[] hollow) {
		// A dent in the bed of the sea.
		if (sea.holds(flow.lowest(hollow))) {
			return null;
		}

		int rim = beyond(hollow);
		fill(hollow, Double.NEGATIVE_INFINITY);

		if (rim >= 0) {
			taken[rim] = 0.0f;
		}

		int count = hollow.length;
		double[] ground = new double[count];
		double inflow = 0.0;
		double rain = 0.0;
		double dryness = 0.0;
		double celsius = 0.0;

		for (int k = 0; k < count; k++) {
			int i = hollow[k];
			int block = air.block(i);
			ground[k] = flow.surface(i);
			inflow = Math.max(inflow, flow.accumulated(i));
			rain += air.rain()[block];
			dryness += air.dryness()[block];
			celsius += air.celsius()[block];
		}

		Arrays.sort(ground);
		double full = flow.filled(hollow[0]);
		// A gap is as low as its water has cut it.
		double worn = full - (rim >= 0 && flow.isGap(rim) ? UNDER_GAP
				: wear(count, inflow, celsius / count));
		double spill = Math.max(Math.min(full, SEA_LEVEL), worn);
		double loss = cellShare * (settings.lakeEvaporationFactor() * dryness - rain) / count;
		Basin basin = new Basin(hollow, ground[0], inflow, loss, spill);
		double whole = Math.floor(spill);

		if (whole - ground[0] < lakes.leastDepth()) {
			return null;
		}

		if (loss * Hollows.countBelow(ground, spill) > inflow) {
			return basin;
		}

		fill(hollow, whole);

		if (rim >= 0) {
			taken[rim] = (float) Math.max(0.0, loss * Hollows.countBelow(ground, whole));
		}

		if (worn < spill) {
			heldBySea.add(new Held(hollow, ground[0], worn));
		}

		return null;
	}

	private void fill(final int[] hollow, final double whole) {
		for (int i : hollow) {
			level[i] = flow.surface(i) < whole ? (float) whole : Float.NEGATIVE_INFINITY;
		}
	}

	/**
	 * Lowers the lakes whose sill was kept at the sea's level though their water runs into a closed
	 * basin below it. One worn down to its floor is gone.
	 */
	private void lowerIntoBasins() {
		int[] mouths = flow.mouths();

		for (Held lake : heldBySea) {
			double rest = restLevel(mouths[lake.cells[0]]);

			if (rest < SEA_LEVEL) {
				double whole = Math.floor(Math.max(rest, lake.worn));
				fill(lake.cells, whole - lake.floor < lakes.leastDepth()
						? Double.NEGATIVE_INFINITY : whole);
			}
		}
	}

	/**
	 * Finds where the water of a closed basin stands, by balancing what flows in against what the
	 * lake loses from the surface that would give it. Sediment levels the lowest ground, and where
	 * the water would hardly cover it, what is left is a dry playa, which is where salt collects.
	 */
	private void settleClosed(final Basin basin) {
		// Ground the water reaches without first having to rise over a ridge between.
		double[] reached = Arrays.stream(basin.cells).mapToDouble(flow::filled).sorted().toArray();
		double settled = basin.highest;

		if (basin.loss * Hollows.countBelow(reached, settled) > basin.inflow) {
			settled = Hollows.balance(reached, basin.loss, basin.inflow, settled);
		}

		double whole = Math.floor(settled);
		double levelled = Math.floor(Math.max(basin.floor + LEAST_SEDIMENT, Math.min(
				reached[(int) (lakes.levelledShare() * (reached.length - 1))],
				Math.min(basin.highest, basin.floor + lakes.deepestSediment()))));
		boolean lake = whole - levelled >= lakes.leastDepth();

		for (int i : basin.cells) {
			if (lake && flow.filled(i) < whole) {
				level[i] = (float) whole;
				terminal[i] = true;
			}

			if (flow.filled(i) <= levelled) {
				flat[i] = (float) levelled;
				playa[i] = !lake;
			}
		}
	}

	/** Blocks the sill of a hollow has worn down. */
	private double wear(final int cells, final double inflow, final double celsius) {
		double area = cells * flow.spacing() * flow.spacing();
		double time = lerp(lakes.icyWear(), 1.0, Math.clamp((celsius - lakes.icyCelsius())
				/ (lakes.iceFreeCelsius() - lakes.icyCelsius()), 0.0, 1.0));
		double whole = inflow < settings.channelFlow() ? lakes.dryWear()
				: lakes.sillCut() * Math.sqrt(inflow / settings.channelFlow());

		return whole * time / (1.0 + area / lakes.slowWearBlocks());
	}

	/**
	 * Marks every cell whose water never gets down to the level that rivers grade to.
	 *
	 * @param mouths the cell where each cell's water ends up
	 */
	boolean[] endorheic(final int[] mouths) {
		boolean[] closed = new boolean[flow.size()];

		for (int i = 0; i < closed.length; i++) {
			closed[i] = !isDrowned(mouths[i]);
		}

		return closed;
	}
}
