package com.fury.terramax.core.fluvial;

import java.util.Arrays;

/**
 * One river, from its spring to where it joins a larger one or ends. Arrays run downstream.
 *
 * <p>Starts as cells of the lattice. {@link RiverPaths}, {@link RiverBends} and
 * {@link RiverLevels} then fill in the rest, in that order.
 */
final class RiverStem {
	/** Samples of {@link #cellRoom} on each link from cell to cell. */
	static final int ROOM_SAMPLES = 8;

	/** Blocks over which a river that ends on dry ground seeps away. */
	private static final double SEEPING = 2_500.0;

	/** The spring's cell in the world, which tells rivers apart whoever solved them. */
	final long spring;

	/** Middles of the cells it runs through, with the bed and the flow there. */
	final double[] cellX;
	final double[] cellZ;
	final double[] cellBed;
	final double[] cellFlow;

	/** How far the river may stray from the line between the cells, at even steps along it. */
	final double[] cellRoom;

	/** Whether it runs out in a closed basin rather than in the sea or a larger river. */
	final boolean endsInland;

	/** The river this one runs into, or null. */
	RiverStem into;

	/** The point of {@link #into} where the two meet. */
	int joinAt;

	/** The finished path, with what the lattice says of each point. */
	double[] x;
	double[] z;
	double[] flow;
	double[] bed;

	/** The path before it bends, and how far bends may carry it from there. */
	double[] baseX;
	double[] baseZ;
	double[] baseRoom;

	/** Half the width at each point. */
	double[] half;

	/** Water level at each point, in whole blocks. */
	double[] level;

	/**
	 * Whether the point lies in a lake its river runs through. From where a river first meets a
	 * lake to where it last leaves it there is only the lake, so no bend leads out and back in.
	 */
	boolean[] inLake;

	RiverStem(
			final long spring, final double[] cellX, final double[] cellZ,
			final double[] cellBed, final double[] cellFlow, final double[] cellRoom,
			final boolean endsInland, final RiverStem into) {
		this.spring = spring;
		this.cellX = cellX;
		this.cellZ = cellZ;
		this.cellBed = cellBed;
		this.cellFlow = cellFlow;
		this.cellRoom = cellRoom;
		this.endsInland = endsInland;
		this.into = into;
	}

	int points() {
		return x.length;
	}

	/** Blocks along a path from its start to each point. */
	static double[] lengths(final double[] x, final double[] z) {
		double[] along = new double[x.length];

		for (int i = 1; i < along.length; i++) {
			along[i] = along[i - 1] + Math.hypot(x[i] - x[i - 1], z[i] - z[i - 1]);
		}

		return along;
	}

	/** Ends the river at one of its points, short of the one it ran into. */
	void endAt(final int last) {
		x = Arrays.copyOf(x, last + 1);
		z = Arrays.copyOf(z, last + 1);
		flow = Arrays.copyOf(flow, last + 1);
		bed = Arrays.copyOf(bed, last + 1);
		half = Arrays.copyOf(half, last + 1);
		inLake = Arrays.copyOf(inLake, last + 1);
		into = null;
	}

	/** Lets the river dwindle toward its end, where it seeps away. */
	void seepAway() {
		double[] along = lengths(x, z);
		double length = along[along.length - 1];

		for (int i = 0; i < flow.length; i++) {
			double left = Math.min(1.0, (length - along[i]) / SEEPING);

			if (half != null) {
				half[i] *= RiverSize.width(flow[i] * left) / RiverSize.width(flow[i]);
			}

			flow[i] *= left;
		}
	}

	/** Ends the river at one of its points, which moves onto a point of another river. */
	void endOn(final int last, final RiverStem other, final int point) {
		int kept = Math.max(2, Math.min(last + 1, points()));
		x = Arrays.copyOf(x, kept);
		z = Arrays.copyOf(z, kept);
		flow = Arrays.copyOf(flow, kept);
		bed = Arrays.copyOf(bed, kept);
		x[kept - 1] = other.x[point];
		z[kept - 1] = other.z[point];
		into = other;
		joinAt = point;
	}
}
