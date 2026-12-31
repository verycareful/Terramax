// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

import java.util.Map;
import java.util.Queue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Supplier;

/**
 * Results that take long to work out, one for each square of the world, kept for all who need them.
 *
 * <p>Only one thread works out any given one. A future per square holds up only the threads
 * waiting for the same one, which {@code computeIfAbsent} would not: that holds a bin lock, so
 * an unrelated square hashing to the same bin would wait behind it.
 *
 * @param <T> what is worked out for a square
 */
public final class SharedResults<T> {
	private final int kept;
	private final Map<Place, CompletableFuture<T>> results = new ConcurrentHashMap<>();

	/**
	 * First in, first out rather than least recently used, which would put a write on the hottest
	 * path in the generator. The bound stops a wide render from holding all it ever touched.
	 */
	private final Queue<Place> order = new ConcurrentLinkedQueue<>();

	private record Place(long x, long z) {
	}

	/** @param kept results held at once */
	public SharedResults(final int kept) {
		this.kept = kept;
	}

	public int size() {
		return results.size();
	}

	/** Whether the result for a square is there already. */
	public boolean isDone(final long x, final long z) {
		CompletableFuture<T> known = results.get(new Place(x, z));

		return known != null && known.isDone() && !known.isCompletedExceptionally();
	}

	/**
	 * The result for a square.
	 *
	 * @param x    number of the square, counted from the world's origin
	 * @param make works it out. Must give the same whoever asks
	 */
	public T at(final long x, final long z, final Supplier<T> make) {
		Place place = new Place(x, z);
		CompletableFuture<T> known = results.get(place);

		if (known != null) {
			return Waiting.on(known);
		}

		CompletableFuture<T> mine = new CompletableFuture<>();
		CompletableFuture<T> others = results.putIfAbsent(place, mine);

		if (others != null) {
			return Waiting.on(others);
		}

		try {
			T made = make.get();
			mine.complete(made);
			order.add(place);
			evictOldest();

			return made;
		} catch (RuntimeException | Error failure) {
			// An uncompleted future left behind would block every later reader for good.
			results.remove(place, mine);
			mine.completeExceptionally(failure);

			throw failure;
		}
	}

	private void evictOldest() {
		while (results.size() > kept) {
			Place oldest = order.poll();

			if (oldest == null) {
				return;
			}

			results.remove(oldest);
		}
	}
}
