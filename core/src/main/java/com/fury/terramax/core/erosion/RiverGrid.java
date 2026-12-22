package com.fury.terramax.core.erosion;

import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;
import java.util.Arrays;
import java.util.stream.IntStream;

/** The large rivers around a window, and how low they let the ground wear. */
final class RiverGrid {
	private static final double CELL = 16.0;

	/** Blocks past the solved square, as in {@link StyleGrid}. */
	private static final double BORDER = 128.0;

	/** A node this close to a river, just over half a cell's diagonal, counts as on it. */
	private static final double ON_RIVER = 12.0;

	/** Added to the distance asked about, for what a node misses between itself and a point. */
	private static final double LOOKUP_SLACK = 24.0;

	/** Fall per block of the lowest ground, going away from a river. */
	private static final double FLOOR_FALL = 0.06;

	/** Rise per block of the lowest ground, going away from a lower river: a valley side. */
	private static final double FLOOR_RISE = 0.6;

	/** Stands for no floor at all. */
	private static final double NO_FLOOR = -1e4;

	/** Stands for a river too far away to matter. */
	private static final double FAR = 1e4;

	/** Two passes each way carry a distance around the bends a river makes. */
	private static final int SWEEPS = 4;

	private final DrainageMap drainage;
	private final double minDischarge;
	private final double originX;
	private final double originZ;
	private final int size;
	private final double[] distance;

	/** Bed height at nodes on a large river, NaN elsewhere. */
	private final double[] bed;

	private final Lattice floor;

	RiverGrid(
			final DrainageMap drainage, final ErosionSettings.Rivers settings,
			final ErosionGrid uplift,
			final double centreX, final double centreZ, final double half) {
		this.drainage = drainage;
		this.minDischarge = settings.minDischarge();
		this.size = (int) (2.0 * (half + BORDER) / CELL) + 1;
		this.originX = centreX - half - BORDER;
		this.originZ = centreZ - half - BORDER;
		this.distance = new double[size * size];
		this.bed = new double[size * size];

		IntStream.range(0, size * size).parallel().forEach(c -> {
			DrainageSample river = drainage.sample(nodeX(c), nodeZ(c), false);
			distance[c] = river.distance();
			bed[c] = isLarge(river) && river.distance() < ON_RIVER
					? river.channelElevation() : Double.NaN;
		});

		this.floor = findFloor(uplift);
	}

	private double nodeX(final int c) {
		return originX + c % size * CELL;
	}

	private double nodeZ(final int c) {
		return originZ + c / size * CELL;
	}

	/** Enough water to hold the ground at its bed. */
	private boolean isLarge(final DrainageSample river) {
		return river.hasChannel() && river.discharge() >= minDischarge;
	}

	/** The bed of a large river within {@code reach} of a point, or NaN. */
	double bedWithin(final double reach, final double x, final double z) {
		int c = (int) Math.round((z - originZ) / CELL) * size + (int) Math.round((x - originX) / CELL);

		if (distance[c] >= reach + LOOKUP_SLACK) {
			return Double.NaN;
		}

		DrainageSample river = drainage.sample(x, z, false);

		return isLarge(river) && river.distance() < reach ? river.channelElevation() : Double.NaN;
	}

	/**
	 * Lowest the ground may wear.
	 *
	 * <p>Without it, the land beside a river on high ground wears to the sea and leaves the
	 * river on a wall.
	 */
	double floorAt(final double x, final double z) {
		return floor.at(x, z);
	}

	private Lattice findFloor(final ErosionGrid uplift) {
		double[] falling = new double[bed.length];
		double[] rising = new double[bed.length];
		Arrays.fill(falling, Double.NEGATIVE_INFINITY);
		Arrays.fill(rising, Double.POSITIVE_INFINITY);

		for (int c = 0; c < bed.length; c++) {
			if (!Double.isNaN(bed[c])) {
				falling[c] = Math.min(bed[c], uplift.heightAt(nodeX(c), nodeZ(c)));
				rising[c] = falling[c];
			}
		}

		sweep((c, from, blocks) -> {
			falling[c] = Math.max(falling[c], falling[from] - FLOOR_FALL * blocks);
			rising[c] = Math.min(rising[c], rising[from] + FLOOR_RISE * blocks);
		});

		double[] lowest = new double[bed.length];

		for (int c = 0; c < lowest.length; c++) {
			lowest[c] = Math.max(NO_FLOOR, Math.min(falling[c], rising[c]));
		}

		return new Lattice(originX, originZ, CELL, size, lowest);
	}

	/** The rivers whose beds lie below the sea, for the part of the window that is kept. */
	DrownedMouths mouths(
			final ErosionSettings.Rivers settings,
			final double centreX, final double centreZ, final double half) {
		double[] away = new double[bed.length];
		double[] low = new double[bed.length];
		Arrays.fill(away, FAR);

		for (int c = 0; c < bed.length; c++) {
			if (bed[c] < WindowSolver.SHORE) {
				away[c] = distance[c];
				low[c] = bed[c];
			}
		}

		sweep((c, from, blocks) -> {
			double through = away[from] + blocks;

			if (through < away[c]) {
				away[c] = through;
				low[c] = low[from];
			}
		});

		return new DrownedMouths(
				new Lattice(originX, originZ, CELL, size, away).crop(centreX, centreZ, half),
				new Lattice(originX, originZ, CELL, size, low).crop(centreX, centreZ, half),
				settings.halfWidth(), settings.mouthReach());
	}

	@FunctionalInterface
	private interface Relaxation {
		void relax(int node, int neighbour, double blocks);
	}

	/** Carries values from node to neighbour across the whole grid, forward and back in turn. */
	private void sweep(final Relaxation relaxation) {
		int nodes = size * size;

		for (int pass = 0; pass < SWEEPS; pass++) {
			for (int q = 0; q < nodes; q++) {
				int c = pass % 2 == 0 ? q : nodes - 1 - q;
				int i = c % size;
				int j = c / size;

				for (int k = 0; k < Neighbours.COUNT; k++) {
					int a = i + Neighbours.DX[k];
					int b = j + Neighbours.DZ[k];

					if (a >= 0 && b >= 0 && a < size && b < size) {
						relaxation.relax(c, b * size + a, CELL * Neighbours.LENGTH[k]);
					}
				}
			}
		}
	}
}
