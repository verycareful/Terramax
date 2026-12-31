// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/**
 * Climate over a lattice, one reading for each block of cells: it changes far more slowly than
 * the ground.
 *
 * @param across    blocks along a row of the lattice
 * @param cells     cells along the side of a block
 * @param rain      rain on it
 * @param dryness   how much more water the air could hold
 * @param celsius   temperature at the ground
 */
record Air(int across, int cells, double[] rain, double[] dryness, double[] celsius) {
	Air(final int across, final int down, final int cells) {
		this(across, cells,
				new double[across * down], new double[across * down], new double[across * down]);
	}

	/** The block that holds a cell of the lattice. */
	int block(final int i) {
		int width = across * cells;

		return i / width / cells * across + i % width / cells;
	}
}
