package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SharedResults;

/**
 * The whole drainage subsystem behind one lookup.
 *
 * <p>The only drainage type that terrain and erosion talk to. The world is cut into square
 * areas, and the one a column lies in knows every channel that could be the nearest to it.
 * Neighbouring areas agree on all they share, as {@link RiverArea} explains, so a column's
 * answer depends on its position alone.
 */
public final class DrainageMap {
	private final HeightField uplift;
	private final LandNodes land;
	private final RiverShaper shaper;
	private final DrainageSettings settings;

	private final LakeMap lakes;
	private final SharedResults<RiverArea> areas;

	/** Reused per thread. The query runs for every column and must not allocate. */
	private final ThreadLocal<NearestChannel> scratch =
			ThreadLocal.withInitial(NearestChannel::new);

	public DrainageMap(
			final long seed, final HeightField uplift, final MoistureField moisture,
			final TemperatureField temperature, final DrainageSettings settings) {
		this.uplift = uplift;
		this.land = new LandNodes(uplift, moisture, settings.latticeBlocks());
		this.lakes = new LakeMap(uplift, moisture, temperature, this::areaAt, settings);
		this.shaper = new RiverShaper(seed, uplift, lakes);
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

		return areas.at(x, z, () -> RiverArea.solve(x, z, land, settings));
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
	 * show more, these are the rivers as they lie in the finished ground, bends and all.
	 */
	public RiversBeside riversBeside(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).riversBeside(worldX, worldZ, shaper);
	}

	/**
	 * Works out the lakes of a square, one map after another. Each takes all threads, and many
	 * threads that run into the same one unprepared would mostly wait for each other.
	 */
	public void prepareLakes(final double centreX, final double centreZ, final double half) {
		double square = settings.lakes().squareBlocks();

		for (double z = centreZ - half; z < centreZ + half + square; z += square) {
			for (double x = centreX - half; x < centreX + half + square; x += square) {
				lakeSurfaceAt(Math.min(x, centreX + half), Math.min(z, centreZ + half));
			}
		}
	}

	/**
	 * Water level of a lake this point can lie in, or {@link DrainageSample#NO_LAKE}.
	 *
	 * <p>Unlike {@link #sample}, which knows lakes on the lattice of rivers for views too wide to
	 * show more, these are the lakes as they lie in the finished ground.
	 */
	public double lakeSurfaceAt(final double worldX, final double worldZ) {
		return lakes.levelAt(worldX, worldZ);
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

	public boolean playaAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).playaAt(worldX, worldZ);
	}

	public boolean terminalLakeAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).terminalLakeAt(worldX, worldZ);
	}
}
