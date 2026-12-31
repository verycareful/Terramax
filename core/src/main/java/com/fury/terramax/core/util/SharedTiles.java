// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

import java.lang.ref.SoftReference;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;
import java.util.stream.IntStream;

/**
 * Values on a grid laid over the whole world, kept in square tiles.
 *
 * <p>Neighbouring squares look up nearly the same ground, and looking it up costs more than
 * working on it. A value depends on its place in the world alone, so it makes no difference
 * which square asked first. Tiles are given up when memory runs short.
 *
 * @param <T> all values of one tile, row by row
 */
public final class SharedTiles<T> {
	/** Grid nodes along the side of a tile. */
	private final int side;

	private final int tilesKept;

	private final Maker<T> maker;

	/** Most recently used last. Guarded by itself. */
	private final Map<Place, Tile> tiles = new LinkedHashMap<>(16, 0.75f, true) {
		private static final long serialVersionUID = 1L;

		@Override
		protected boolean removeEldestEntry(final Map.Entry<Place, Tile> eldest) {
			return size() > tilesKept;
		}
	};

	/** Works out a tile. Runs on many threads, and must not ask for other tiles. */
	@FunctionalInterface
	public interface Maker<T> {
		/** @param firstX number of the tile's first node along x, counted from the world's origin */
		T make(long firstX, long firstZ, int side);
	}

	/** Takes over one node: its number in the tile, and in the grid being filled. */
	@FunctionalInterface
	public interface Reader<T> {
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

	/** @param side grid nodes along the side of a tile */
	public SharedTiles(final int side, final int tilesKept, final Maker<T> maker) {
		this.side = side;
		this.tilesKept = tilesKept;
		this.maker = maker;
	}

	/** Reads a square of nodes, working out in parallel what no square has needed before. */
	public void read(final long firstX, final long firstZ, final int size, final Reader<T> reader) {
		read(firstX, firstZ, size, size, reader);
	}

	/** The same for a rectangle of nodes. */
	public void read(
			final long firstX, final long firstZ, final int width, final int depth,
			final Reader<T> reader) {
		long west = Math.floorDiv(firstX, side);
		long north = Math.floorDiv(firstZ, side);
		int across = (int) (Math.floorDiv(firstX + width - 1, side) - west) + 1;
		int down = (int) (Math.floorDiv(firstZ + depth - 1, side) - north) + 1;
		List<Tile> wanted = IntStream.range(0, across * down)
				.mapToObj(t -> tile(new Place(west + t % across, north + t / across))).toList();

		// Tiles another square is busy with come last, so that no thread waits while there is work.
		List<Tile> busy = wanted.parallelStream()
				.filter(tile -> !copy(tile.getUnlessBusy(), tile.place, firstX, firstZ, width, depth, reader))
				.toList();
		busy.parallelStream()
				.forEach(tile -> copy(tile.get(), tile.place, firstX, firstZ, width, depth, reader));
	}

	private Tile tile(final Place place) {
		synchronized (tiles) {
			return tiles.computeIfAbsent(place, Tile::new);
		}
	}

	private boolean copy(
			final T values, final Place place,
			final long firstX, final long firstZ, final int width, final int depth,
			final Reader<T> reader) {
		if (values == null) {
			return false;
		}

		int offsetX = (int) (place.x() * side - firstX);
		int offsetZ = (int) (place.z() * side - firstZ);

		for (int j = Math.max(0, -offsetZ); j < Math.min(side, depth - offsetZ); j++) {
			for (int i = Math.max(0, -offsetX); i < Math.min(side, width - offsetX); i++) {
				reader.read(values, j * side + i, (j + offsetZ) * width + i + offsetX);
			}
		}

		return true;
	}
}
