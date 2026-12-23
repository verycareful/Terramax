package com.fury.terramax.core.fluvial;

/**
 * A square of cells in the middle of a square lattice.
 *
 * @param first its first column, and its first row
 * @param side  cells along its side
 */
record LatticeSquare(int first, int side) {
	boolean holds(final FlowLattice lattice, final int i) {
		int x = lattice.cellX(i) - first;
		int z = lattice.cellZ(i) - first;

		return x >= 0 && z >= 0 && x < side && z < side;
	}

	/** Number in the lattice of the square's c-th cell, counted row by row. */
	int inLattice(final FlowLattice lattice, final int c) {
		return lattice.index(first + c % side, first + c / side);
	}

	/** The square with this many cells more on each side. */
	LatticeSquare grown(final int cells) {
		return new LatticeSquare(first - cells, side + 2 * cells);
	}
}
