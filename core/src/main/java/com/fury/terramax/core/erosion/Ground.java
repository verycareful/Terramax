// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.geology.RockGrid;
import com.fury.terramax.core.geology.RockHistory;

/** What the solver needs to know about each node of a grid, besides its height. */
final class Ground {
	/** Nodes whose height is given: sea, large rivers, and the edge of the grid. */
	final boolean[] outlet;

	/** Blocks raised per unit of time. */
	final double[] raise;

	final double[] streamPower;

	/** Height the crust here can carry. Raising slows as the ground gets there. */
	final double[] carried;

	/** Slope the ground holds, as a share of what its rock can. */
	final double[] hold;

	final RockGrid rocks;

	/** Catchment area below which streams hardly cut, in square blocks. */
	final double[] headArea;

	/** How strongly soil rounds the ground, 0 where the height is given. */
	final double[] creep;

	/** Lowest height the ground may wear to. */
	final double[] floor;

	/** Highest that a steep river leaves it, infinite away from one. */
	final double[] ceiling;

	Ground(final int nodes, final RockHistory history) {
		outlet = new boolean[nodes];
		raise = new double[nodes];
		streamPower = new double[nodes];
		carried = new double[nodes];
		hold = new double[nodes];
		rocks = new RockGrid(history, nodes);
		headArea = new double[nodes];
		creep = new double[nodes];
		floor = new double[nodes];
		ceiling = new double[nodes];
	}

	/** Steepest slope a node holds where its surface stands at a height. */
	double steepest(final int node, final double height) {
		return hold[node] * rocks.at(node, height).steepest();
	}
}
