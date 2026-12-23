package com.fury.terramax.core.fluvial;

import java.util.Arrays;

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
 */
final class StandingWater {
	/**
	 * Bisection steps when solving a lake level.
	 *
	 * <p>Twenty-four halvings resolve a 1,000-block depression to well under a block,
	 * which is finer than the terrain can express, so the answer is exact for every
	 * purpose the world has.
	 */
	private static final int BISECTION_STEPS = 24;

	/** Water this shallow is not a lake. Below it a closed basin reads as a dry floor. */
	private static final double PLAYA_DEPTH_BLOCKS = 1.0;

	private final FlowLattice flow;
	private final DrainageSettings settings;
	private final double[] rain;
	private final double[] dryness;

	private final double[] level;
	private final boolean[] terminal;
	private final boolean[] playa;
	private final boolean[] sink;
	private final int[] depression;

	/**
	 * @param flow    routed and accumulated as if every hollow spilled: until the water
	 *                balance is known, there is no telling which do
	 * @param rain    rain on each cell
	 * @param dryness how much more water the air over each cell could hold
	 */
	StandingWater(
			final FlowLattice flow, final double[] rain, final double[] dryness,
			final DrainageSettings settings) {
		this.flow = flow;
		this.settings = settings;
		this.rain = rain;
		this.dryness = dryness;

		int size = flow.size();
		this.level = new double[size];
		this.terminal = new boolean[size];
		this.playa = new boolean[size];
		this.sink = new boolean[size];
		this.depression = new int[size];
		Arrays.fill(level, DrainageSample.NO_LAKE);
		Arrays.fill(depression, -1);

		resolve();
	}

	/** Water level over a cell, or {@link DrainageSample#NO_LAKE}. */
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

	/** True where a closed basin would drain out of itself, and does not. */
	boolean isSink(final int i) {
		return sink[i];
	}

	/**
	 * Finds each hollow.
	 *
	 * <p>Depressions come out of the flood already grouped: priority-flood raises every
	 * cell to the level of the lowest rim it sits behind, so one connected run of cells
	 * sharing a filled elevation is one depression, and that elevation is its spill
	 * point. Nothing has to be searched for.
	 */
	private void resolve() {
		int size = flow.size();
		int[] stack = new int[size];
		int[] group = new int[size];

		for (int start = 0; start < size; start++) {
			if (depression[start] >= 0 || !flow.submerged(start)) {
				continue;
			}

			double spill = flow.filled(start);
			int count = 0;
			int top = 0;
			stack[top++] = start;
			depression[start] = start;

			while (top > 0) {
				int i = stack[--top];
				group[count++] = i;

				int ix = flow.cellX(i);
				int iz = flow.cellZ(i);

				for (int nz = Math.max(0, iz - 1); nz <= Math.min(flow.depth() - 1, iz + 1); nz++) {
					for (int nx = Math.max(0, ix - 1); nx <= Math.min(flow.width() - 1, ix + 1); nx++) {
						int j = flow.index(nx, nz);

						if (depression[j] < 0 && flow.submerged(j) && flow.filled(j) == spill) {
							depression[j] = start;
							stack[top++] = j;
						}
					}
				}
			}

			// In the order of the lattice, so that sums over a hollow come out the same in
			// every lattice that holds it.
			Arrays.sort(group, 0, count);
			solve(group, count, spill);
		}
	}

	/**
	 * Where one depression's water surface settles, by balancing inflow against
	 * evaporation from the surface that inflow would create.
	 *
	 * <p>Area grows with level, so loss grows with level while inflow does not. There is
	 * therefore exactly one crossing and bisection finds it. Three outcomes fall out of
	 * where that crossing lies: at or above the rim the lake overflows and the basin is
	 * exorheic, between rim and floor it is a terminal lake, and at or below the floor
	 * there is not enough water to stand at all and what is left is a dry playa, which
	 * is where salt collects.
	 *
	 * <p>A lake evaporates at the <b>potential</b> rate, not the Turc-Pike rate the land
	 * around it uses. That difference is the point: open water has an unlimited supply
	 * to evaporate from, which is why a lake in a desert loses so much more than the
	 * desert beside it.
	 */
	private void solve(final int[] group, final int count, final double spill) {
		double[] surfaces = new double[count];
		double inflow = 0.0;
		double drynessSum = 0.0;
		double rainSum = 0.0;

		for (int k = 0; k < count; k++) {
			int i = group[k];
			surfaces[k] = flow.surface(i);
			inflow = Math.max(inflow, flow.accumulated(i));
			drynessSum += dryness[i];
			rainSum += rain[i];
		}

		Arrays.sort(surfaces);

		// A sill this shallow does not survive, and neither does the hollow behind it.
		// A river ponding behind a few blocks of rock incises through the sill, and the
		// same incision drains what was ponded, so the depression ends up as ordinary
		// valley floor rather than as a lake.
		//
		// Both halves of that matter. Letting every sampling artifact in the lattice close
		// a basin puts most of an arid region beyond reach of the sea. Filling these to the
		// rim instead puts a fifth of the land under water, against about 2 percent on Earth.
		if (spill - surfaces[0] < settings.closedBasinMinDepthBlocks()) {
			return;
		}

		double potential = settings.evaporationFactor() * (drynessSum / count);
		double lossPerCell = potential - rainSum / count;

		// Where rain outweighs evaporation the loss is negative, and the lake fills to its
		// rim whatever its catchment does.
		if (lossPerCell * count <= inflow) {
			fill(group, count, spill, false);
			return;
		}

		double low = surfaces[0];
		double high = spill;

		for (int step = 0; step < BISECTION_STEPS; step++) {
			double mid = (low + high) * 0.5;

			if (lossPerCell * countBelow(surfaces, mid) < inflow) {
				low = mid;
			} else {
				high = mid;
			}
		}

		double settled = (low + high) * 0.5;

		if (settled <= surfaces[0] + PLAYA_DEPTH_BLOCKS) {
			dryOut(group, count, surfaces[0]);
		} else {
			fill(group, count, settled, true);
		}

		close(group, count);
	}

	/** How many of the cells have their ground below a candidate water level. */
	private static int countBelow(final double[] sortedSurfaces, final double level) {
		int low = 0;
		int high = sortedSurfaces.length;

		while (low < high) {
			int mid = (low + high) >>> 1;

			if (sortedSurfaces[mid] < level) {
				low = mid + 1;
			} else {
				high = mid;
			}
		}

		return low;
	}

	/** Lakes stand at whole blocks, as rivers do, so that the two meet without a step. */
	private void fill(
			final int[] group, final int count, final double balance, final boolean neverFull) {
		double settled = Math.floor(balance);

		for (int k = 0; k < count; k++) {
			int i = group[k];

			if (flow.surface(i) < settled) {
				level[i] = settled;
				terminal[i] = neverFull;
			}
		}
	}

	/**
	 * Marks the salt pan a hollow leaves when it dries out.
	 *
	 * <p>The pan is the floor alone. The group covers everything that would be under water
	 * if the depression filled to its rim, most of which is dry hillside above it.
	 */
	private void dryOut(final int[] group, final int count, final double floor) {
		for (int k = 0; k < count; k++) {
			playa[group[k]] = flow.surface(group[k]) <= floor + PLAYA_DEPTH_BLOCKS;
		}
	}

	/**
	 * Stops the flow at whichever cells drain out of a hollow.
	 *
	 * <p>Membership decides that, not elevation. Every cell in a filled depression
	 * shares one filled value, and so does the rim it would spill over, which is
	 * not in the group because it is not submerged. Testing for a lower
	 * downstream neighbour would therefore never fire.
	 */
	private void close(final int[] group, final int count) {
		for (int k = 0; k < count; k++) {
			int next = flow.downstream(group[k]);
			sink[group[k]] = next < 0 || depression[next] != depression[group[k]];
		}
	}

	/**
	 * Marks every cell whose water never reaches the sea.
	 *
	 * <p><b>Endorheism is a climate outcome here, not a topological one, and it has to
	 * be.</b> Priority-flood removes every internal sink by construction, so after it
	 * runs there is no such thing as ground with no way out. What closes a basin is a lake
	 * that never fills to its rim, or dries out: water arrives, evaporates, and the chain to
	 * the sea is broken there even though the ground beyond it still slopes downhill.
	 * Everything upstream is closed with it, which is why the Caspian's catchment is
	 * endorheic up to the Volga's headwaters.
	 */
	boolean[] endorheic() {
		boolean[] closed = new boolean[flow.size()];

		// Pop order visits a cell after the cell it drains into.
		for (int i : flow.processOrder()) {
			int next = flow.downstream(i);
			closed[i] = sink[i] || (next >= 0 && closed[next]);
		}

		return closed;
	}
}
