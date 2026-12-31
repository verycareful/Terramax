// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.FractalNoise2D;
import com.fury.terramax.core.util.SharedResults;
import com.fury.terramax.core.util.SolvedFiles;
import com.fury.terramax.core.util.SolvedStore;
import com.fury.terramax.core.watch.LandWatch;

/**
 * The whole drainage subsystem behind one lookup.
 *
 * <p>The only drainage type that terrain and erosion talk to. The world is cut into square
 * areas, and the one a column lies in knows every channel that could be the nearest to it.
 * Neighbouring areas agree on all they share, as {@link RiverArea} explains, so a column's
 * answer depends on its position alone.
 */
public final class DrainageMap {
	private static final long SALT_FLOOR = 0x9B05688C2B3E6C1FL;

	/** Share of level floor around a place from which it belongs to that floor, and how that wanders. */
	private static final double FLOOR_SHARE = 0.25;
	private static final double FLOOR_SHARE_RANGE = 0.3;
	private static final double FLOOR_WAVELENGTH = 160.0;

	private final HeightField uplift;
	private final AirNodes air;
	private final LandNodes land;
	private final LandNodes coarseLand;
	private final RiverShaper shaper;
	private final FractalNoise2D floorEdge;
	private final DrainageSettings settings;
	private final LandWatch watch;

	private final SharedResults<RiverArea> areas;
	private volatile SolvedStore<RiverArea> store = SolvedStore.none();

	/** Reused per thread. The query runs for every column and must not allocate. */
	private final ThreadLocal<NearestChannel> scratch =
			ThreadLocal.withInitial(NearestChannel::new);

	/**
	 * @param moisture followed to every place asked about, so its own lattice does not matter
	 * @param watch    told how far each area is
	 */
	public DrainageMap(
			final long seed, final HeightField uplift, final MoistureField moisture,
			final TemperatureField temperature, final DrainageSettings settings, final LandWatch watch) {
		this.watch = watch;
		this.uplift = uplift;
		DrainageSettings coarse = settings.coarse();
		this.air = new AirNodes(uplift, moisture, temperature, coarse.latticeBlocks());
		this.land = new LandNodes(uplift, air, settings.latticeBlocks(), settings.climateCells());
		this.coarseLand = new LandNodes(uplift, air, coarse.latticeBlocks(), coarse.climateCells());
		this.shaper = new RiverShaper(seed, uplift);
		this.floorEdge = FractalNoise2D.standard(seed ^ SALT_FLOOR, 3, FLOOR_WAVELENGTH);
		this.areas = new SharedResults<>(settings.areaCacheLimit());
		this.settings = settings;
	}

	public DrainageSettings settings() {
		return settings;
	}

	/** How two areas describe the finished rivers both hold. See {@link RiverArea#compareRivers}. */
	public RiverArea.Comparison compareRivers(final RiverArea one, final RiverArea other) {
		return one.compareRivers(other, shaper);
	}

	/** How many areas are held solved, for the cost reporting. */
	public int solvedAreas() {
		return areas.size();
	}

	/** The area covering this point, solved once and shared. */
	public RiverArea areaAt(final double worldX, final double worldZ) {
		long x = (long) Math.floor(worldX / settings.areaBlocks());
		long z = (long) Math.floor(worldZ / settings.areaBlocks());

		return areas.at(x, z, () -> store.load(x, z).orElseGet(() -> solve(x, z)));
	}

	/** Stores the area before anybody has it, since the rivers it hands out are shaped on the way. */
	private RiverArea solve(final long x, final long z) {
		watch.traceRivers(x, z, 0.0);

		try {
			RiverArea solved = RiverArea.solve(x, z, uplift, land, coarseLand, settings,
					done -> watch.traceRivers(x, z, done));
			store.save(x, z, solved);

			return solved;
		} finally {
			watch.riversTraced(x, z);
		}
	}

	/** Looks for areas here before solving them, and leaves every solved one here. */
	public void keepIn(final SolvedStore<RiverArea> areaStore) {
		store = areaStore;
	}

	/** How areas of this world are kept in files. */
	public SolvedFiles.Format<RiverArea> format() {
		return RiverArea.format(uplift, settings);
	}

	/** Everything the terrain needs to know about drainage at one column. */
	public DrainageSample sample(final double worldX, final double worldZ) {
		RiverArea area = areaAt(worldX, worldZ);
		NearestChannel nearest = scratch.get();

		nearest.reset();
		nearest.fallbackHalfSpacing(settings.channelSpacingTargetBlocks() * 0.5);
		area.channels().offerNear(worldX, worldZ, nearest);

		if (!nearest.found()) {
			// No channel, but there can still be a lake: a closed depression with no
			// stream reaching it is exactly where standing water collects.
			return new DrainageSample(uplift.heightAt(worldX, worldZ), Double.MAX_VALUE, 0.0, 0, 1.0,
					area.lakeSurfaceAt(worldX, worldZ), area.endorheicAt(worldX, worldZ));
		}

		return new DrainageSample(
				nearest.elevation1,
				nearest.distance1,
				nearest.discharge1,
				nearest.order1,
				nearest.hillslope(),
				area.lakeSurfaceAt(worldX, worldZ),
				area.endorheicAt(worldX, worldZ));
	}

	/**
	 * The rivers beside one column.
	 *
	 * <p>Unlike {@link #sample}, which knows channels as straight lines for views too wide to
	 * show more, these are the rivers with all their bends. They are as
	 * planned before the ground wears: {@link StreamMap} knows them as they lie in it.
	 */
	public RiversBeside riversBeside(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).riversBeside(worldX, worldZ, shaper);
	}

	/** Noise that breaks up banks and the edges of falls. */
	FractalNoise2D ragged() {
		return shaper.ragged();
	}

	/** Rain that runs off each node of a square grid, in the unit of a river's flow. */
	double[] runoff(final double west, final double north, final int size, final double cell) {
		double block = settings.coarse().latticeBlocks();
		// The climate of a block belongs to its middle.
		long firstX = (long) Math.floor(west / block - 0.5);
		long firstZ = (long) Math.floor(north / block - 0.5);
		int across = (int) Math.ceil(size * cell / block) + 2;
		Air over = new Air(across, across, 1);
		air.read(firstX, firstZ, across, across, over);
		double[] each = new double[across * across];
		double share = Math.pow(cell / settings.flowSquareBlocks(), 2.0);

		for (int c = 0; c < each.length; c++) {
			each[c] = share * WholeBasins.runoff(
					over.rain()[c], settings.evaporationFactor() * over.dryness()[c]);
		}

		double[] runoff = new double[size * size];

		for (int c = 0; c < runoff.length; c++) {
			double a = (west + c % size * cell) / block - 0.5 - firstX;
			double b = (north + c / size * cell) / block - 0.5 - firstZ;
			int i = (int) a;
			int j = (int) b;
			int from = j * across + i;
			runoff[c] = lerp(lerp(each[from], each[from + 1], a - i),
					lerp(each[from + across], each[from + across + 1], a - i), b - j);
		}

		return runoff;
	}

	/**
	 * Works out the areas a square lies in, one after another, and shapes the rivers near it. Many
	 * threads that ran into the same one unprepared would mostly wait for each other.
	 */
	public void prepare(final double centreX, final double centreZ, final double half) {
		double area = settings.areaBlocks();

		for (double z = centreZ - half; z < centreZ + half + area; z += area) {
			for (double x = centreX - half; x < centreX + half + area; x += area) {
				areaAt(Math.min(x, centreX + half), Math.min(z, centreZ + half))
						.shapeRivers(centreX - half, centreZ - half, centreX + half, centreZ + half, shaper);
			}
		}
	}

	/** Whether the rivers here are known. Asking about them then takes no solve. */
	public boolean isSolved(final double worldX, final double worldZ) {
		return areas.isDone((long) Math.floor(worldX / settings.areaBlocks()),
				(long) Math.floor(worldZ / settings.areaBlocks()));
	}

	/** How many areas a rectangle lies in. */
	public int areasWithin(final double west, final double north, final double east, final double south) {
		double area = settings.areaBlocks();

		return (int) ((Math.floor(east / area) - Math.floor(west / area) + 1.0)
				* (Math.floor(south / area) - Math.floor(north / area) + 1.0));
	}

	/** How many areas of a rectangle are yet to be solved. */
	public int unsolvedWithin(final double west, final double north, final double east, final double south) {
		double area = settings.areaBlocks();
		int unsolved = 0;

		for (long z = (long) Math.floor(north / area); z <= (long) Math.floor(south / area); z++) {
			for (long x = (long) Math.floor(west / area); x <= (long) Math.floor(east / area); x++) {
				unsolved += areas.isDone(x, z) ? 0 : 1;
			}
		}

		return unsolved;
	}

	/** Water level of a lake this point can lie in, or {@link DrainageSample#NO_LAKE}. */
	public double lakeSurfaceAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).lakeSurfaceAt(worldX, worldZ);
	}

	/**
	 * Above this many blocks per pixel, the valley a channel cuts cannot be drawn.
	 *
	 * <p>A tenth of the channel spacing. A channel's valley is wider than the channel, so
	 * this is conservative: the carve is already hard to see well before it is dropped.
	 */
	public double channelVisibleBelowBlocks() {
		return settings.channelSpacingTargetBlocks() * 0.1;
	}

	/** Where the water of this point ends up: the same number all over one river's basin. */
	public long mouthAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).mouthAt(worldX, worldZ);
	}

	/**
	 * The level the ground here wears down to: 0, or less in a closed basin whose lake or dry
	 * floor lies below the sea.
	 */
	public double shoreAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).shoreAt(worldX, worldZ);
	}

	/** True in a closed basin. The sea does not get in, however low the ground. */
	public boolean isCutOff(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).endorheicAt(worldX, worldZ);
	}

	/**
	 * The level that sediment fills lower ground to: that of the dry floor the place lies on or
	 * drains to. {@link Double#NEGATIVE_INFINITY} where there is none. Two floors part along an uneven line.
	 */
	public double sedimentAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).sedimentAt(worldX, worldZ,
				FLOOR_SHARE + FLOOR_SHARE_RANGE * floorEdge.sample(worldX, worldZ));
	}

	public boolean playaAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).playaAt(worldX, worldZ);
	}

	public boolean terminalLakeAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).terminalLakeAt(worldX, worldZ);
	}
}
