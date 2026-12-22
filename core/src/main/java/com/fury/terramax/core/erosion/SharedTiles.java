package com.fury.terramax.core.erosion;

import java.lang.ref.SoftReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.IntStream;

/**
 * Values on a grid laid over the whole world, kept in square tiles.
 *
 * <p>Neighbouring windows look up nearly the same ground, and looking it up costs more than
 * wearing it down. A value depends on its place in the world alone, so it makes no difference
 * which window asked first. Tiles are given up when memory runs short.
 *
 * @param <T> all values of one tile, row by row
 */
final class SharedTiles<T> {
	/** Blocks along the side of a tile. Every cell size divides it. */
	private static final double TILE_BLOCKS = 1_024.0;

	/** A few more than four neighbouring windows need together. */
	private static final int TILES_KEPT = 1_400;

	/** Grid nodes along the side of a tile. */
	final int side;

	private final Maker<T> maker;

	/** Most recently used last. Guarded by itself. */
	private final Map<Place, Tile> tiles = new LinkedHashMap<>(16, 0.75f, true) {
		private static final long serialVersionUID = 1L;

		@Override
		protected boolean removeEldestEntry(final Map.Entry<Place, Tile> eldest) {
			return size() > TILES_KEPT;
		}
	};

	/** Works out a tile. Runs on many threads, and must not ask for other tiles. */
	@FunctionalInterface
	interface Maker<T> {
		/** @param firstX number of the tile's first node along x, counted from the world's origin */
		T make(long firstX, long firstZ, int side);
	}

	/** Takes over one node: its number in the tile, and in the grid being filled. */
	@FunctionalInterface
	interface Reader<T> {
		void read(T tile, int from, int to);
	}

	private record Place(long x, long z) {
	}

	private final class Tile {
		private final Place place;
		private final ReentrantLock lock = new ReentrantLock();
		private SoftReference<T> values = new SoftReference<>(null);

		Tile(final Place place) {
			this.place = place;
		}

		T get() {
			lock.lock();

			try {
				T known = values.get();

				if (known == null) {
					known = maker.make(place.x() * side, place.z() * side, side);
					values = new SoftReference<>(known);
				}

				return known;
			} finally {
				lock.unlock();
			}
		}

		/** The values, or null while another thread is working them out. */
		T getUnlessBusy() {
			if (!lock.tryLock()) {
				return null;
			}

			try {
				return get();
			} finally {
				lock.unlock();
			}
		}
	}

	SharedTiles(final double cell, final Maker<T> maker) {
		this.side = (int) (TILE_BLOCKS / cell);
		this.maker = maker;
	}

	/** Reads a square of nodes, working out in parallel what no window has needed before. */
	void read(final long firstX, final long firstZ, final int size, final Reader<T> reader) {
		long west = Math.floorDiv(firstX, side);
		long north = Math.floorDiv(firstZ, side);
		int across = (int) (Math.floorDiv(firstX + size - 1, side) - west) + 1;
		int down = (int) (Math.floorDiv(firstZ + size - 1, side) - north) + 1;
		List<Tile> wanted = IntStream.range(0, across * down)
				.mapToObj(t -> tile(new Place(west + t % across, north + t / across))).toList();

		// Tiles another window is busy with come last, so that no thread waits while there is work.
		List<Tile> busy = wanted.parallelStream()
				.filter(tile -> !copy(tile.getUnlessBusy(), tile.place, firstX, firstZ, size, reader))
				.toList();
		busy.parallelStream()
				.forEach(tile -> copy(tile.get(), tile.place, firstX, firstZ, size, reader));
	}

	private Tile tile(final Place place) {
		synchronized (tiles) {
			return tiles.computeIfAbsent(place, Tile::new);
		}
	}

	private boolean copy(
			final T values, final Place place,
			final long firstX, final long firstZ, final int size, final Reader<T> reader) {
		if (values == null) {
			return false;
		}

		int offsetX = (int) (place.x() * side - firstX);
		int offsetZ = (int) (place.z() * side - firstZ);

		for (int j = Math.max(0, -offsetZ); j < Math.min(side, size - offsetZ); j++) {
			for (int i = Math.max(0, -offsetX); i < Math.min(side, size - offsetX); i++) {
				reader.read(values, j * side + i, (j + offsetZ) * size + i + offsetX);
			}
		}

		return true;
	}
}
