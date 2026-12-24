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
 * <p>Drainage finds lakes on a lattice and gives each a reach a little past its shore, inside
 * which any ground under its level is water. Real ground dips between the nodes, so at the
 * end of the reach it can lie under the level, and the water would stand there as a wall. In
 * such a gap the ground is raised to a rim, with a bank falling away on both sides. How wide the
 * rim is varies from place to place, or it would run as straight as the lattice does.
 */
final class LakeGrid {
	/** Blocks the rim stands above the water. Reading the grid back rounds a crest off. */
	private static final double RIM = 3.0;

	/** Fall per block of the banks. */
	private static final double BANK_FALL = 0.5;

	/** Furthest the flat top of the rim reaches from the edge. */
	private static final double RIM_WIDTH = 48.0;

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
			double needed = Math.max(level[c], level[from]) + RIM;

			if (level[c] != level[from] && needed > rim[c] && needed > uplift.heightAt(
					levels.originX() + c % size * levels.cell(),
					levels.originZ() + c / size * levels.cell())) {
				rim[c] = needed;
			}
		});
		System.arraycopy(rim, 0, bank, 0, bank.length);
		GridSweep.run(size, levels.cell(), (c, from, blocks) -> {
			if (bank[from] - BANK_FALL * blocks > bank[c]) {
				bank[c] = bank[from] - BANK_FALL * blocks;
				rim[c] = rim[from];
			}
		});

		double[] raised = new double[level.length];
		double[] ground = new double[level.length];
		double[] low = new double[level.length];

		for (int c = 0; c < low.length; c++) {
			double x = levels.originX() + c % size * levels.cell();
			double z = levels.originZ() + c / size * levels.cell();
			double width = RIM_WIDTH * Math.clamp(0.5 + wander.sample(x, z), 0.0, 1.0);
			raised[c] = Math.max(NO_LIMIT, Math.min(rim[c], bank[c] + BANK_FALL * width));
			ground[c] = uplift.heightAt(x, z);
			low[c] = level[c] == DrainageSample.NO_LAKE ? NO_LIMIT
					: Math.min(level[c] + RIM, ground[c]);
		}

		// Around a lake the limit falls away as a bank does. Dropped at once, it would be smoothed
		// into the shore and leave a chasm there.
		GridSweep.run(size, levels.cell(), (c, from, blocks) -> {
			if (level[c] == DrainageSample.NO_LAKE) {
				low[c] = Math.max(low[c], low[from] - BANK_FALL * blocks);
			}
		});

		for (int c = 0; c < low.length; c++) {
			low[c] = Math.max(raised[c], Math.min(low[c], ground[c]));
		}

		return new LakeGrid(levels,
				new Lattice(levels.originX(), levels.originZ(), levels.cell(), size, low));
	}

	/** Lowest the ground may lie here. In a lake, this is its bed. */
	double lowestAt(final double x, final double z) {
		return lowest == null ? NO_LIMIT : lowest.smoothAt(x, z);
	}

	/**
	 * True where this point is under a lake, whose bed neither rises nor wears. A lake's level is
	 * known a little past its shore as well, where the land stands over it.
	 */
	boolean covers(final double x, final double z, final double uplift) {
		return lowest != null && uplift < levels.nearest(x, z)
				&& lowest.smoothAt(x, z) < levels.nearest(x, z);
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
