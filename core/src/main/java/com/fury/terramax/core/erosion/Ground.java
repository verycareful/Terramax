package com.fury.terramax.core.erosion;

/** What the solver needs to know about each node of a grid, besides its height. */
final class Ground {
	/** Nodes whose height is given: sea, large rivers, and the edge of the grid. */
	final boolean[] outlet;

	/** Blocks raised per unit of time. */
	final double[] raise;

	final double[] streamPower;

	/** Steepest slope the ground holds. */
	final double[] maxSlope;

	/** Catchment area below which streams hardly cut, in square blocks. */
	final double[] headArea;

	final double[] creep;
	final double[] cliffs;

	/** Height by which the hard layers are shifted here, so that they undulate. */
	final double[] layerShift;

	/** Lowest height the ground may wear to. */
	final double[] floor;

	Ground(final int nodes) {
		outlet = new boolean[nodes];
		raise = new double[nodes];
		streamPower = new double[nodes];
		maxSlope = new double[nodes];
		headArea = new double[nodes];
		creep = new double[nodes];
		cliffs = new double[nodes];
		layerShift = new double[nodes];
		floor = new double[nodes];
	}
}
