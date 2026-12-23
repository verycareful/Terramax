package com.fury.terramax.core.erosion;

import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.util.FractalNoise2D;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;

/**
 * The lakes around a window, and the ground that holds them.
 *
 * <p>Drainage finds lakes on a lattice of a thousand blocks and gives each a reach, inside
 * which any ground under its level is water. Real ground dips between those nodes, so at the
 * end of the reach it can lie far under the level, and the water would stand there as a wall.
 * The ground is therefore raised to a rim along the whole edge of the reach, with a bank
 * falling away on both sides. How far the rim reaches into the lake varies from place to place,
 * or its shore would run as straight as the lattice does.
 */
final class LakeGrid {
	/** Blocks the rim stands above the water. Reading the grid back rounds a crest off. */
	private static final double RIM = 3.0;

	/** Fall per block of the banks. */
	private static final double BANK_FALL = 0.5;

	/** Furthest the flat top of the rim reaches from the edge. */
	private static final double RIM_WIDTH = 350.0;

	/** Stands for no lower limit at all. */
	private static final double NO_LIMIT = -1e4;

	/** No lakes at all. Holds no grid: a solved window keeps its lakes for as long as it lives. */
	private static final LakeGrid NONE = new LakeGrid(null, null);

	/** Water level at each node, or {@link DrainageSample#NO_LAKE}. Null where there are none. */
	private final Lattice levels;

	/** Lowest height the lakes allow, or null where there are none. */
	private final Lattice lowest;

	private LakeGrid(final Lattice levels, final Lattice lowest) {
		this.levels = levels;
		this.lowest = lowest;
	}

	/**
	 * @param levels water level at each node, or {@link DrainageSample#NO_LAKE}
	 * @param wander noise around zero that shapes the rim
	 */
	static LakeGrid of(
			final Lattice levels, final ErosionGrid uplift, final FractalNoise2D wander) {
		double[] level = levels.values();

		if (Arrays.stream(level).allMatch(value -> value == DrainageSample.NO_LAKE)) {
			return NONE;
		}

		int size = levels.size();

		// The rim each node is nearest to in height, and the bank falling away from it.
		double[] rim = new double[level.length];
		double[] bank = new double[level.length];
		Arrays.fill(rim, NO_LIMIT);

		GridSweep.run(size, levels.cell(), (c, from, blocks) -> {
			if (level[c] != level[from]) {
				rim[c] = Math.max(rim[c], Math.max(level[c], level[from]) + RIM);
			}
		});
		System.arraycopy(rim, 0, bank, 0, bank.length);
		GridSweep.run(size, levels.cell(), (c, from, blocks) -> {
			if (bank[from] - BANK_FALL * blocks > bank[c]) {
				bank[c] = bank[from] - BANK_FALL * blocks;
				rim[c] = rim[from];
			}
		});

		double[] low = new double[level.length];

		for (int c = 0; c < low.length; c++) {
			double x = levels.originX() + c % size * levels.cell();
			double z = levels.originZ() + c / size * levels.cell();
			double width = RIM_WIDTH * Math.clamp(0.5 + wander.sample(x, z), 0.0, 1.0);
			double raised = Math.max(NO_LIMIT, Math.min(rim[c], bank[c] + BANK_FALL * width));

			low[c] = level[c] == DrainageSample.NO_LAKE ? raised
					: Math.max(raised, Math.min(level[c] + RIM, uplift.heightAt(x, z)));
		}

		return new LakeGrid(levels,
				new Lattice(levels.originX(), levels.originZ(), levels.cell(), size, low));
	}

	/** Lowest the ground may lie here. In a lake, this is its bed. */
	double lowestAt(final double x, final double z) {
		return lowest == null ? NO_LIMIT : lowest.at(x, z);
	}

	/** The same at a node of the grid the lakes were given on. */
	double lowestAtNode(final int c) {
		return lowest == null ? NO_LIMIT : lowest.values()[c];
	}

	/** True where this point is under a lake, whose bed neither rises nor wears. */
	boolean covers(final double x, final double z) {
		return lowest != null && lowest.at(x, z) < levels.nearest(x, z);
	}

	void writeTo(final DataOutputStream out) throws IOException {
		out.writeBoolean(lowest != null);

		if (lowest != null) {
			levels.writeTo(out);
			lowest.writeTo(out);
		}
	}

	static LakeGrid readFrom(final DataInputStream in) throws IOException {
		return in.readBoolean()
				? new LakeGrid(Lattice.readFrom(in), Lattice.readFrom(in)) : NONE;
	}

	LakeGrid crop(final double centreX, final double centreZ, final double half) {
		return lowest == null ? this : new LakeGrid(
				levels.crop(centreX, centreZ, half), lowest.crop(centreX, centreZ, half));
	}
}
