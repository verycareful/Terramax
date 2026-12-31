// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/**
 * A square of cells within a lattice.
 *
 * @param firstX its first column
 * @param firstZ its first row
 * @param side   cells along its side
 */
record LatticeSquare(int firstX, int firstZ, int side) {
	boolean holds(final FlowLattice lattice, final int i) {
		int x = lattice.cellX(i) - firstX;
		int z = lattice.cellZ(i) - firstZ;

		return x >= 0 && z >= 0 && x < side && z < side;
	}

	/** Number in the lattice of the square's c-th cell, counted row by row. */
	int inLattice(final FlowLattice lattice, final int c) {
		return lattice.index(firstX + c % side, firstZ + c / side);
	}

	/** The square with this many cells more on each side. */
	LatticeSquare grown(final int cells) {
		return new LatticeSquare(firstX - cells, firstZ - cells, side + 2 * cells);
	}
}
