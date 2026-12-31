// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

/**
 * Remembers what a pure function of a lattice cell gave.
 *
 * <p>Holds a fixed number of answers, a new one taking the place of an old one that shares its
 * slot. There are no locks: an entry never changes once made, so a thread sees either a whole
 * answer or none, and at worst works out again what another thread just did.
 */
public final class CellMemo<T> {
	/** A power of two. Covers a square of 64 cells without two sharing a slot. */
	private static final int SIDE = 64;

	private final CellFunction<T> function;
	private final Entry<T>[] entries;

	/** Must give the same answer for a cell every time, and one that never changes. */
	@FunctionalInterface
	public interface CellFunction<T> {
		T at(long cellX, long cellZ);
	}

	private record Entry<T>(long cellX, long cellZ, T value) {
	}

	@SuppressWarnings("unchecked")
	public CellMemo(final CellFunction<T> function) {
		this.function = function;
		this.entries = (Entry<T>[]) new Entry<?>[SIDE * SIDE];
	}

	public T at(final long cellX, final long cellZ) {
		int slot = (int) (cellZ & (SIDE - 1)) * SIDE + (int) (cellX & (SIDE - 1));
		Entry<T> known = entries[slot];

		if (known != null && known.cellX == cellX && known.cellZ == cellZ) {
			return known.value;
		}

		T fresh = function.at(cellX, cellZ);
		entries[slot] = new Entry<>(cellX, cellZ, fresh);

		return fresh;
	}
}
