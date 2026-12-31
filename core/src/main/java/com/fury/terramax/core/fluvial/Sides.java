// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/** Sets of sides of a lattice, as bits. */
final class Sides {
	static final int NONE = 0;
	static final int WEST = 1;
	static final int EAST = 2;
	static final int NORTH = 4;
	static final int SOUTH = 8;
	static final int ALL = WEST | EAST | NORTH | SOUTH;

	private Sides() {
	}

	/** The sides that a cell lies within so many cells of. */
	static int within(final FlowLattice flow, final int i, final int cells) {
		int x = flow.cellX(i);
		int z = flow.cellZ(i);

		return (x < cells ? WEST : NONE) | (x >= flow.width() - cells ? EAST : NONE)
				| (z < cells ? NORTH : NONE) | (z >= flow.depth() - cells ? SOUTH : NONE);
	}
}
