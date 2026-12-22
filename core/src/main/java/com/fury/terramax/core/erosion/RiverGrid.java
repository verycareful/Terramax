package com.fury.terramax.core.erosion;

import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.util.FractalNoise2D;
import java.util.Arrays;
import java.util.stream.IntStream;

/** The large rivers and the lakes around a window, and how low they let the ground wear. */
final class RiverGrid {
	/** Blocks past the solved square, as in {@link StyleGrid}. */
	private static final double BORDER = 128.0;

	/** A node this many cells from a river, just over half a cell's diagonal, counts as on it. */
	private static final double ON_RIVER_CELLS = 0.75;

	/** Cells added to the distance asked about, for what a node misses between itself and a point. */
	private static final double LOOKUP_SLACK_CELLS = 1.5;

	/** Fall per block of the lowest ground, going away from a river. */
	private static final double FLOOR_FALL = 0.06;

	/** Rise per block of the lowest ground, going away from a lower river: a valley side. */
	private static final double FLOOR_RISE = 0.6;

	/** Stands for no floor at all. */
	private static final double NO_FLOOR = -1e4;

	/** Stands for a river too far away to matter. */
	private static final double FAR = 1e4;

	private final DrainageMap drainage;
	private final double minDischarge;
	private final double cell;
	private final double originX;
	private final double originZ;
	private final int size;
	private final double[] distance;

	/** Bed height at nodes on a large river, NaN elsewhere. */
	private final double[] bed;

	private final Lattice floor;
	private final LakeGrid lakes;

	/**
	 * @param wander noise around zero that shapes the shores of lakes
	 * @param cell   blocks between the nodes rivers are looked up at, by far the largest cost
	 */
	RiverGrid(
			final DrainageMap drainage, final ErosionSettings.Rivers settings,
			final ErosionGrid uplift, final FractalNoise2D wander,
			final double cell, final double centreX, final double centreZ, final double half) {
		this.drainage = drainage;
		this.minDischarge = settings.minDischarge();
		this.cell = cell;
		this.size = (int) (2.0 * (half + BORDER) / cell) + 1;
		this.originX = centreX - half - BORDER;
		this.originZ = centreZ - half - BORDER;
		this.distance = new double[size * size];
		this.bed = new double[size * size];
		double[] lakeLevel = new double[size * size];

		IntStream.range(0, size * size).parallel().forEach(c -> {
			DrainageSample river = drainage.sample(nodeX(c), nodeZ(c));
			distance[c] = river.distance();
			bed[c] = isLarge(river) && river.distance() < ON_RIVER_CELLS * cell
					? river.channelElevation() : Double.NaN;
			lakeLevel[c] = river.lakeSurface() > WindowSolver.SHORE
					? river.lakeSurface() : DrainageSample.NO_LAKE;
		});

		this.lakes = LakeGrid.of(new Lattice(originX, originZ, cell, size, lakeLevel), uplift, wander);

		// A river crosses a lake on its bed and leaves it over the rim.
		for (int c = 0; c < bed.length; c++) {
			bed[c] = Math.max(bed[c], lakes.lowestAtNode(c));
		}

		this.floor = findFloor(uplift);
	}

	private double nodeX(final int c) {
		return originX + c % size * cell;
	}

	private double nodeZ(final int c) {
		return originZ + c / size * cell;
	}

	LakeGrid lakes() {
		return lakes;
	}

	/** Enough water to hold the ground at its bed. */
	private boolean isLarge(final DrainageSample river) {
		return river.hasChannel() && river.discharge() >= minDischarge;
	}

	/** The bed of a large river within {@code reach} of a point, or NaN. */
	double bedWithin(final double reach, final double x, final double z) {
		int c = (int) Math.round((z - originZ) / cell) * size + (int) Math.round((x - originX) / cell);

		if (distance[c] >= reach + LOOKUP_SLACK_CELLS * cell) {
			return Double.NaN;
		}

		DrainageSample river = drainage.sample(x, z);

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

		GridSweep.run(size, cell, (c, from, blocks) -> {
			falling[c] = Math.max(falling[c], falling[from] - FLOOR_FALL * blocks);
			rising[c] = Math.min(rising[c], rising[from] + FLOOR_RISE * blocks);
		});

		double[] lowest = new double[bed.length];

		for (int c = 0; c < lowest.length; c++) {
			lowest[c] = Math.max(NO_FLOOR, Math.min(falling[c], rising[c]));
		}

		return new Lattice(originX, originZ, cell, size, lowest);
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

		GridSweep.run(size, cell, (c, from, blocks) -> {
			double through = away[from] + blocks;

			if (through < away[c]) {
				away[c] = through;
				low[c] = low[from];
			}
		});

		return new DrownedMouths(
				new Lattice(originX, originZ, cell, size, away).crop(centreX, centreZ, half),
				new Lattice(originX, originZ, cell, size, low).crop(centreX, centreZ, half),
				lakes.crop(centreX, centreZ, half),
				settings.halfWidth(), settings.mouthReach());
	}
}
