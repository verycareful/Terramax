// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

import java.util.Optional;

/**
 * Keeps what was solved for squares of the world for later, across restarts.
 *
 * <p>Only a saving of time: what is read back equals what a new solve would give, so a store
 * may lose anything at any moment. It must never hand over anything of another world.
 *
 * @param <T> what is solved for a square
 */
public interface SolvedStore<T> {
	/** A store that keeps nothing. */
	static <T> SolvedStore<T> none() {
		return new SolvedStore<>() {
			@Override
			public Optional<T> load(final long indexX, final long indexZ) {
				return Optional.empty();
			}

			@Override
			public boolean has(final long indexX, final long indexZ) {
				return false;
			}

			@Override
			public void save(final long indexX, final long indexZ, final T solved) {
			}
		};
	}

	/** What was kept for the square of this number, or empty if it has to be solved. */
	Optional<T> load(long indexX, long indexZ);

	/** Whether {@link #load} is likely to find it. Reads nothing. */
	boolean has(long indexX, long indexZ);

	void save(long indexX, long indexZ, T solved);
}
