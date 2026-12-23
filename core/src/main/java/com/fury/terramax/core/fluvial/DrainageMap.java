package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.terrain.HeightField;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;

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

	/**
	 * Solved areas, guarded so only one thread solves any given one.
	 *
	 * <p>A solve takes a good part of a second, so duplicating it is the expensive mistake.
	 * A future per key serialises only the threads racing for the same area and leaves every
	 * other one free, which {@code computeIfAbsent} would not: that holds a bin lock, so an
	 * unrelated area hashing to the same bin would block behind it.
	 */
	private final Map<Place, CompletableFuture<RiverArea>> areas = new ConcurrentHashMap<>();

	/**
	 * Insertion order, so the cache can be bounded without a lock.
	 *
	 * <p>First-in-first-out rather than least-recently-used, which would put a write on the
	 * hottest path in the generator. The bound exists to stop a world-spanning render
	 * holding every area it ever touched, not to optimise a hit rate.
	 */
	private final Queue<Place> order = new ConcurrentLinkedQueue<>();

	/** Reused per thread. The query runs for every column and must not allocate. */
	private final ThreadLocal<NearestChannel> scratch =
			ThreadLocal.withInitial(NearestChannel::new);

	/** An area, counted in areas from the world's origin. */
	private record Place(long x, long z) {
	}

	public DrainageMap(
			final long seed, final HeightField uplift, final MoistureField moisture,
			final DrainageSettings settings) {
		this.uplift = uplift;
		this.land = new LandNodes(uplift, moisture, settings.latticeBlocks());
		this.shaper = new RiverShaper(seed, uplift);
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
		Place place = new Place(
				(long) Math.floor(worldX / settings.areaBlocks()),
				(long) Math.floor(worldZ / settings.areaBlocks()));
		CompletableFuture<RiverArea> pending = areas.get(place);

		if (pending != null) {
			return pending.join();
		}

		CompletableFuture<RiverArea> mine = new CompletableFuture<>();
		CompletableFuture<RiverArea> existing = areas.putIfAbsent(place, mine);

		if (existing != null) {
			return existing.join();
		}

		try {
			RiverArea solved = RiverArea.solve(place.x, place.z, land, settings);
			mine.complete(solved);
			order.add(place);
			evictOldest();

			return solved;
		} catch (RuntimeException | Error failure) {
			// Never leave an uncompleted future in the map, or every later reader of
			// this area blocks on it forever and world generation stops.
			areas.remove(place, mine);
			mine.completeExceptionally(failure);

			throw failure;
		}
	}

	private void evictOldest() {
		while (areas.size() > settings.areaCacheLimit()) {
			Place oldest = order.poll();

			if (oldest == null) {
				return;
			}

			areas.remove(oldest);
		}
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

	public boolean playaAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).playaAt(worldX, worldZ);
	}

	public boolean terminalLakeAt(final double worldX, final double worldZ) {
		return areaAt(worldX, worldZ).terminalLakeAt(worldX, worldZ);
	}
}
