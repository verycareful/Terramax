package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntToDoubleFunction;

/**
 * Finds the lakes whose deepest point lies in one square of the world.
 *
 * <p>The ground around the square is flooded on a fine lattice, so that a lake stands in a hollow
 * that is really there, under the lowest way out of it. A lake belongs to the square with its
 * deepest point alone, and that square always sees the same ground around it. So everyone who
 * asks for the lake is told the same.
 */
final class LakeSquare {
	/** Stands for the bed of the sea: water that gets there is gone. */
	private static final double SEA_BED = -1e8;

	/** Above any sea bed and below any land. */
	private static final double UNDER_ALL_LAND = -1e7;

	/**
	 * A lake.
	 *
	 * @param level in whole blocks
	 * @param cells those under water, as numbers in the flooded lattice
	 */
	record Lake(double level, int[] cells) {
	}

	/**
	 * Climate over the lattice, one reading for each block of cells.
	 *
	 * @param side blocks along the lattice
	 */
	record Air(int side, int airCells, double[] rain, double[] dryness, double[] celsius) {
		int block(final int cellX, final int cellZ) {
			return cellZ / airCells * side + cellX / airCells;
		}
	}

	private final FlowLattice flow;
	private final double[] ground;
	private final Air air;
	private final IntToDoubleFunction riverFlow;
	private final DrainageSettings settings;
	private final LakeSettings lakes;

	/** Size of a cell beside those that flows are counted in. */
	private final double cellShare;

	private LakeSquare(
			final FlowLattice flow, final double[] ground, final Air air,
			final IntToDoubleFunction riverFlow, final DrainageSettings settings) {
		this.flow = flow;
		this.ground = ground;
		this.air = air;
		this.riverFlow = riverFlow;
		this.settings = settings;
		this.lakes = settings.lakes();
		this.cellShare = Math.pow(lakes.cellBlocks() / settings.latticeBlocks(), 2.0);
	}

	/**
	 * @param flow      a fresh lattice over the square and its margin
	 * @param ground    height at each of its cells
	 * @param riverFlow what the rivers bring to a cell, or 0 where that is not known
	 */
	static List<Lake> find(
			final FlowLattice flow, final double[] ground, final Air air,
			final IntToDoubleFunction riverFlow, final DrainageSettings settings) {
		return new LakeSquare(flow, ground, air, riverFlow, settings).find();
	}

	private List<Lake> find() {
		System.arraycopy(ground, 0, flow.surface(), 0, ground.length);
		sinkTheSea();
		flow.floodFill(UNDER_ALL_LAND);
		flow.route();
		flow.accumulate(
				i -> flow.surface(i) == SEA_BED ? 0.0 : cellShare * RiverArea.runoff(
						air.rain[block(i)], settings.evaporationFactor() * air.dryness[block(i)]),
				i -> RiverArea.retention(air.dryness[block(i)], lakes.cellBlocks()));

		List<Lake> found = new ArrayList<>();

		for (int[] hollow : Hollows.of(flow)) {
			if (isMine(lowest(hollow))) {
				Lake lake = fill(hollow);

				if (lake != null) {
					found.add(lake);
				}
			}
		}

		return found;
	}

	private int block(final int i) {
		return air.block(flow.cellX(i), flow.cellZ(i));
	}

	private boolean isMine(final int i) {
		int x = flow.cellX(i) - lakes.marginCells();
		int z = flow.cellZ(i) - lakes.marginCells();

		return x >= 0 && z >= 0 && x < lakes.squareCells() && z < lakes.squareCells();
	}

	/** Low ground that reaches the edge is sea. The rest is a hollow like any other. */
	private void sinkTheSea() {
		int[] stack = new int[flow.size()];
		int top = 0;

		for (int i = 0; i < flow.size(); i++) {
			int x = flow.cellX(i);
			int z = flow.cellZ(i);
			boolean edge = x == 0 || z == 0 || x == flow.width() - 1 || z == flow.depth() - 1;

			if (edge && flow.surface(i) < 0.0) {
				flow.surface()[i] = SEA_BED;
				stack[top++] = i;
			}
		}

		while (top > 0) {
			int i = stack[--top];
			int x = flow.cellX(i);
			int z = flow.cellZ(i);

			for (int nz = Math.max(0, z - 1); nz <= Math.min(flow.depth() - 1, z + 1); nz++) {
				for (int nx = Math.max(0, x - 1); nx <= Math.min(flow.width() - 1, x + 1); nx++) {
					int j = flow.index(nx, nz);

					if (flow.surface(j) < 0.0 && flow.surface(j) != SEA_BED) {
						flow.surface()[j] = SEA_BED;
						stack[top++] = j;
					}
				}
			}
		}
	}

	private int lowest(final int[] hollow) {
		int lowest = hollow[0];

		for (int i : hollow) {
			if (ground[i] < ground[lowest]) {
				lowest = i;
			}
		}

		return lowest;
	}

	/** The lake in a hollow, or null if it holds none. */
	private Lake fill(final int[] hollow) {
		int count = hollow.length;
		double[] heights = new double[count];
		double inflow = 0.0;
		double rain = 0.0;
		double dryness = 0.0;
		double celsius = 0.0;

		for (int k = 0; k < count; k++) {
			int i = hollow[k];
			int block = block(i);
			heights[k] = ground[i];
			inflow = Math.max(inflow, Math.max(flow.accumulated(i), riverFlow.applyAsDouble(i)));
			rain += air.rain[block];
			dryness += air.dryness[block];
			celsius += air.celsius[block];
		}

		Arrays.sort(heights);
		double level = flow.filled(hollow[0]) - wear(count, inflow, celsius / count);

		if (level - heights[0] < lakes.leastDepth()) {
			return null;
		}

		double loss = cellShare
				* (settings.lakeEvaporationFactor() * dryness - rain) / count;

		if (loss * Hollows.countBelow(heights, level) > inflow) {
			level = Hollows.balance(heights, loss, inflow, level);
		}

		double whole = Math.floor(level);

		// Ground under the sea's level is filled by the sea.
		if (whole - heights[0] < lakes.leastDepth() || whole <= 0.0) {
			return null;
		}

		return new Lake(whole, Arrays.stream(hollow).filter(i -> ground[i] < whole).toArray());
	}

	/** Blocks the sill of a hollow has worn down. */
	private double wear(final int cells, final double inflow, final double celsius) {
		double area = cells * lakes.cellBlocks() * lakes.cellBlocks();
		double time = lerp(lakes.icyWear(), 1.0, Math.clamp((celsius - lakes.icyCelsius())
				/ (lakes.iceFreeCelsius() - lakes.icyCelsius()), 0.0, 1.0));

		return (lakes.sillWear() + lakes.sillCut() * Math.sqrt(inflow / settings.channelFlow()))
				* time / (1.0 + area / lakes.slowWearBlocks());
	}
}
