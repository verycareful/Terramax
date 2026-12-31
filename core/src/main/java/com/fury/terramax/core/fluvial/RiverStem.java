// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;

/**
 * One river, from its spring to where it joins a larger one or ends. Arrays run downstream.
 *
 * <p>Starts as cells of the lattice. {@link RiverPaths}, {@link RiverBends} and
 * {@link RiverLevels} then fill in the rest, in that order.
 */
final class RiverStem {
	/** Samples of {@link #cellRoom} on each link from cell to cell. */
	static final int ROOM_SAMPLES = 4;

	/** Blocks over which a river that ends on dry ground seeps away. */
	private static final double SEEPING = 2_500.0;

	/** Stands for the basin of a stream, which no lattice has a cell for. */
	private static final int NO_BASIN = -1;

	/** Points that a river shortened at its spring keeps at least. */
	private static final int LEAST_POINTS = 3;

	/** The spring's cell in the world, which tells rivers apart whoever solved them. */
	final long spring;

	/** Where its water ends up, as a cell of the lattice it was found on. */
	final int basin;

	/** Middles of the cells it runs through, with the bed and the flow there. */
	final double[] cellX;
	final double[] cellZ;
	final double[] cellBed;
	final double[] cellFlow;

	/** How far the river may stray from the line between the cells, at even steps along it. */
	final double[] cellRoom;

	/** Whether it runs out in a closed basin rather than in the sea or a larger river. */
	final boolean endsInland;

	/** Whether its water gets to the sea in the end. */
	final boolean reachesSea;

	/** The level its water comes to rest at. See {@link StandingWater#restLevel}. */
	final double restLevel;

	/** Whether it is a small stream found on finished ground. */
	private boolean isStream;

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

	/**
	 * Whether the point, though counted to a lake, lies on land the river has to cross to reach the
	 * open water. It has a bed there, at the level of the lake.
	 */
	boolean[] strait;

	/** Whether the point lies in a lake at least as deep there as the river, so that their floors meet. */
	boolean[] floorsMeet;

	RiverStem(
			final long spring, final int basin, final double[] cellX, final double[] cellZ,
			final double[] cellBed, final double[] cellFlow, final double[] cellRoom,
			final boolean endsInland, final boolean reachesSea, final double restLevel,
			final RiverStem into) {
		this.spring = spring;
		this.basin = basin;
		this.cellX = cellX;
		this.cellZ = cellZ;
		this.cellBed = cellBed;
		this.cellFlow = cellFlow;
		this.cellRoom = cellRoom;
		this.endsInland = endsInland;
		this.reachesSea = reachesSea;
		this.restLevel = restLevel;
		this.into = into;
	}

	/**
	 * A small stream found on finished ground.
	 *
	 * @param room furthest that bends may carry it
	 */
	static RiverStem traced(
			final long spring, final double[] x, final double[] z, final double[] flow,
			final double[] bed, final double room) {
		int last = x.length - 1;
		RiverStem stem = new RiverStem(spring, NO_BASIN, new double[0], new double[0], new double[0],
				new double[] {flow[last]}, new double[0], false, false, Math.min(0.0, bed[last]), null);
		stem.isStream = true;
		stem.x = x;
		stem.z = z;
		stem.flow = flow;
		stem.bed = bed;
		stem.baseX = x.clone();
		stem.baseZ = z.clone();
		stem.baseRoom = new double[x.length];
		Arrays.fill(stem.baseRoom, room);

		return stem;
	}

	boolean isStream() {
		return isStream;
	}

	/** Width at a point, from its flow alone. */
	double widthAt(final int point) {
		return isStream ? RiverSize.streamWidth(flow[point]) : RiverSize.width(flow[point]);
	}

	/** Moves the end onto the nearest point of the river it runs into, near where the two met before that one bent. */
	void endAtNearest(final RiverStem other) {
		int last = points() - 1;
		int nearest = 0;
		double least = Double.MAX_VALUE;

		for (int i = 0; i < other.points(); i++) {
			double away = Math.hypot(other.x[i] - x[last], other.z[i] - z[last]);

			if (away < least) {
				least = away;
				nearest = i;
			}
		}

		x[last] = other.x[nearest];
		z[last] = other.z[nearest];
		baseX[last] = x[last];
		baseZ[last] = z[last];
		joinAt = nearest;
	}

	/**
	 * Writes the river as the lattice gave it, before it has a path.
	 *
	 * @param intoNumber number of the river it runs into, or -1
	 */
	void writeTo(final DataOutputStream out, final int intoNumber) throws IOException {
		out.writeInt(intoNumber);
		out.writeLong(spring);
		out.writeInt(basin);
		out.writeBoolean(endsInland);
		out.writeBoolean(reachesSea);
		out.writeDouble(restLevel);

		for (double[] values : List.of(cellX, cellZ, cellBed, cellFlow, cellRoom)) {
			out.writeInt(values.length);

			for (double value : values) {
				out.writeDouble(value);
			}
		}
	}

	/** @param earlier the rivers of its tree that were written before it */
	static RiverStem readFrom(final DataInputStream in, final List<RiverStem> earlier) throws IOException {
		int into = in.readInt();
		long spring = in.readLong();
		int basin = in.readInt();
		boolean endsInland = in.readBoolean();
		boolean reachesSea = in.readBoolean();
		double restLevel = in.readDouble();

		return new RiverStem(spring, basin, doubles(in), doubles(in), doubles(in), doubles(in),
				doubles(in), endsInland, reachesSea, restLevel, into < 0 ? null : earlier.get(into));
	}

	private static double[] doubles(final DataInputStream in) throws IOException {
		double[] values = new double[in.readInt()];

		for (int i = 0; i < values.length; i++) {
			values[i] = in.readDouble();
		}

		return values;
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
		strait = Arrays.copyOf(strait, last + 1);
		floorsMeet = Arrays.copyOf(floorsMeet, last + 1);
		into = null;
	}

	/**
	 * Puts points at most so far apart along the finished path, on a smooth curve through those it has.
	 * For a river that is about to be laid into the ground: its levels have to be filled in after it.
	 */
	void refine(final double spacing) {
		int pieces = points() - 1;
		int[] parts = new int[pieces];
		int count = 1;

		for (int i = 0; i < pieces; i++) {
			parts[i] = Math.max(1, (int) Math.ceil(Math.hypot(x[i + 1] - x[i], z[i + 1] - z[i]) / spacing));
			count += parts[i];
		}

		int[] piece = new int[count];
		double[] share = new double[count];
		int at = 0;

		for (int i = 0; i < pieces; i++) {
			for (int part = 0; part < parts[i]; part++) {
				piece[at] = i;
				share[at++] = (double) part / parts[i];
			}
		}

		piece[at] = pieces - 1;
		share[at] = 1.0;
		double[] fineX = curved(x, piece, share);
		z = curved(z, piece, share);
		x = fineX;
		flow = between(flow, piece, share);
		bed = between(bed, piece, share);
		half = between(half, piece, share);
		inLake = startOf(inLake, piece, share);
		strait = startOf(strait, piece, share);
		floorsMeet = startOf(floorsMeet, piece, share);
	}

	/** Values on a curve through all those given (Catmull and Rom). */
	private static double[] curved(final double[] values, final int[] piece, final double[] share) {
		double[] fine = new double[piece.length];
		Arrays.setAll(fine, i -> {
			double from = values[piece[i]];
			double to = values[piece[i] + 1];
			double before = values[Math.max(0, piece[i] - 1)];
			double after = values[Math.min(values.length - 1, piece[i] + 2)];
			double t = share[i];

			return from + t / 2.0 * (to - before + t * (2.0 * before - 5.0 * from + 4.0 * to - after
					+ t * (3.0 * (from - to) + after - before)));
		});

		return fine;
	}

	private static double[] between(final double[] values, final int[] piece, final double[] share) {
		double[] fine = new double[piece.length];
		Arrays.setAll(fine, i -> lerp(values[piece[i]], values[piece[i] + 1], share[i]));

		return fine;
	}

	private static boolean[] startOf(final boolean[] values, final int[] piece, final double[] share) {
		boolean[] fine = new boolean[piece.length];

		for (int i = 0; i < fine.length; i++) {
			fine[i] = values[share[i] < 1.0 ? piece[i] : piece[i] + 1];
		}

		return fine;
	}

	/** The river from one of its points on, as one of its own. Takes over what this one runs into. */
	RiverStem startingAt(final int first) {
		int count = points();
		// Where it begins tells it from the river it was part of.
		RiverStem rest = new RiverStem(31 * spring + Double.doubleToLongBits(x[first] + z[first]), basin,
				cellX, cellZ, cellBed, cellFlow, cellRoom, endsInland, reachesSea, restLevel, into);
		rest.joinAt = joinAt;
		rest.x = Arrays.copyOfRange(x, first, count);
		rest.z = Arrays.copyOfRange(z, first, count);
		rest.flow = Arrays.copyOfRange(flow, first, count);
		rest.bed = Arrays.copyOfRange(bed, first, count);
		rest.half = Arrays.copyOfRange(half, first, count);
		rest.inLake = Arrays.copyOfRange(inLake, first, count);
		rest.strait = Arrays.copyOfRange(strait, first, count);
		rest.floorsMeet = Arrays.copyOfRange(floorsMeet, first, count);

		return rest;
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

	/** Lets the river begin at one of its points, unless hardly anything would be left of it. */
	void beginAt(final int first) {
		if (points() - first < LEAST_POINTS) {
			return;
		}

		x = Arrays.copyOfRange(x, first, x.length);
		z = Arrays.copyOfRange(z, first, z.length);
		flow = Arrays.copyOfRange(flow, first, flow.length);
		bed = Arrays.copyOfRange(bed, first, bed.length);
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
