package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/**
 * What each hollow of a routed lattice holds: a lake that overflows, one that never fills, or
 * a dry salt pan.
 *
 * <p><b>Climate decides whether a basin spills, not topography alone.</b> Filling
 * every depression to its rim would put brimming lakes in deserts wherever the
 * ground happens to dip, and would make endorheic basins rare and accidental. On
 * Earth they are common precisely because arid interiors are arid: the Caspian is
 * closed because more water leaves its surface than arrives, not because its rim
 * is unusually high.
 *
 * <p>The lattice comes out changed: in a closed basin all water runs to the floor.
 */
final class StandingWater {
	/** Water this shallow is not a lake. Below it a closed basin reads as a dry floor. */
	private static final double PLAYA_DEPTH_BLOCKS = 1.0;

	private final FlowLattice flow;
	private final Air air;
	private final IntToDoubleFunction gain;
	private final IntToDoubleFunction retention;
	private final DrainageSettings settings;
	private final LakeSettings lakes;

	/** Size of a cell beside the square that flows are counted in. */
	private final double cellShare;

	private final float[] level;
	private final boolean[] terminal;
	private final boolean[] playa;

	private final List<Closed> closedBasins = new ArrayList<>();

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
	 */
	StandingWater(
			final FlowLattice flow, final Air air, final IntToDoubleFunction gain,
			final IntToDoubleFunction retention, final DrainageSettings settings) {
		this.flow = flow;
		this.air = air;
		this.gain = gain;
		this.retention = retention;
		this.settings = settings;
		this.lakes = settings.lakes();
		this.cellShare = settings.cellShare();

		int size = flow.size();
		this.level = new float[size];
		this.terminal = new boolean[size];
		this.playa = new boolean[size];
		Arrays.fill(level, Float.NEGATIVE_INFINITY);

		resolve();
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

	/** True where the ground lies so low that rivers grade to it, and no lake stands on it. */
	boolean isDrowned(final int i) {
		return flow.surface(i) <= settings.baseLevelY() && level[i] == Float.NEGATIVE_INFINITY;
	}

	/** True where a river ends: at sea, in a lake that never fills, or on the floor of a basin. */
	boolean isEnd(final int i) {
		return flow.downstream(i) < 0 || terminal[i] || playa[i] || isDrowned(i);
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
					.flatMapToInt(Arrays::stream).filter(i -> level[i] < flow.filled(i)).toArray());
		}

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
		double spill = flow.filled(hollow[0]) - wear(count, inflow, celsius / count);
		double loss = cellShare * (settings.lakeEvaporationFactor() * dryness - rain) / count;
		Basin basin = new Basin(hollow, ground[0], inflow, loss, spill);
		double whole = Math.floor(spill);

		if (whole - ground[0] < lakes.leastDepth() || whole <= 0.0) {
			return ground[0] <= settings.baseLevelY() ? basin : null;
		}

		if (loss * Hollows.countBelow(ground, spill) > inflow) {
			return basin;
		}

		for (int i : hollow) {
			if (flow.surface(i) < whole) {
				level[i] = (float) whole;
			}
		}

		return null;
	}

	/**
	 * Finds where the water of a closed basin stands, by balancing what flows in against what the
	 * lake loses from the surface that would give it. At or below the floor there is not enough
	 * to stand at all, and what is left is a dry playa, which is where salt collects.
	 */
	private void settleClosed(final Basin basin) {
		// Ground the water reaches without first having to rise over a ridge between.
		double[] reached = Arrays.stream(basin.cells).mapToDouble(flow::filled).sorted().toArray();
		double settled = basin.highest;

		if (basin.loss * Hollows.countBelow(reached, settled) > basin.inflow) {
			settled = Hollows.balance(reached, basin.loss, basin.inflow, settled);
		}

		double whole = Math.floor(settled);
		boolean lake = whole - basin.floor >= lakes.leastDepth() && whole > 0.0;

		for (int i : basin.cells) {
			if (lake && flow.filled(i) < whole) {
				level[i] = (float) whole;
				terminal[i] = true;
			}

			playa[i] = !lake && basin.floor >= 0.0
					&& flow.filled(i) <= basin.floor + PLAYA_DEPTH_BLOCKS;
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
