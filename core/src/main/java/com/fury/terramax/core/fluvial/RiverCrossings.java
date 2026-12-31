// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Ends rivers where they meet others, so that no two ever cross. */
final class RiverCrossings {
	/** Blocks along the side of the squares that pieces of river are sorted into. */
	private static final double SQUARE = 64.0;

	/** The longest piece of a river, which is how far from a crossing its first point can lie. */
	private static final double LONGEST_PIECE = 128.0;

	/** Pieces at the start of a river that may cross another without ending it there. It begins past that one instead. */
	private static final int AT_SPRING = 2;

	private RiverCrossings() {
	}

	/** A piece of one river that crosses a piece of another. */
	private record Crossing(int piece, int other) {
	}

	/** Ends a river where it first meets the one it runs into. */
	static void endWhereMeeting(final RiverStem stem, final RiverStem into) {
		Crossing met = first(stem, into, 0);

		if (met != null) {
			stem.endOn(met.piece + 1, into, met.other);
		}
	}

	/**
	 * Ends each river where it first meets one that is finished. The largest goes first, and is
	 * finished for the rest.
	 *
	 * @param finished takes in the rivers as they are done
	 */
	static void endWhereMeeting(final List<RiverStem> stems, final List<RiverStem> finished) {
		List<RiverStem> largestFirst = new ArrayList<>(stems);
		largestFirst.sort(Comparator.<RiverStem>comparingDouble(s -> -s.cellFlow[s.cellFlow.length - 1])
				.thenComparingLong(s -> s.spring));

		List<Box> boxes = new ArrayList<>(finished.stream().map(Box::of).toList());

		for (RiverStem stem : largestFirst) {
			beginPast(stem, finished, boxes);
			Box box = Box.of(stem);
			Crossing met = null;
			RiverStem other = null;

			for (int d = 0; d < boxes.size(); d++) {
				RiverStem done = finished.get(d);

				if (done == stem.into || !box.meets(boxes.get(d))) {
					continue;
				}

				Crossing here = first(stem, done, AT_SPRING + 1);

				if (here != null && (met == null || here.piece < met.piece)) {
					met = here;
					other = done;
				}
			}

			if (met != null) {
				stem.endOn(met.piece + 1, other, met.other);
			}

			finished.add(stem);
			boxes.add(Box.of(stem));
		}
	}

	/** Moves the spring of a river that rises on top of another one to where it is clear of it. */
	private static void beginPast(final RiverStem stem, final List<RiverStem> finished, final List<Box> boxes) {
		Box box = Box.of(stem);
		int clear = 0;

		for (int d = 0; d < boxes.size(); d++) {
			if (box.meets(boxes.get(d))) {
				RiverStem done = finished.get(d);
				PointSquares squares = new PointSquares(done.x, done.z, done.points(), SQUARE);

				for (int i = 0; i <= Math.min(AT_SPRING, stem.points() - 2); i++) {
					clear = crossing(stem, i, done, squares) >= 0 ? Math.max(clear, i + 1) : clear;
				}
			}
		}

		stem.beginAt(clear);
	}

	private record Box(double west, double east, double north, double south) {
		static Box of(final RiverStem stem) {
			double west = Double.MAX_VALUE;
			double east = -Double.MAX_VALUE;
			double north = Double.MAX_VALUE;
			double south = -Double.MAX_VALUE;

			for (int i = 0; i < stem.points(); i++) {
				west = Math.min(west, stem.x[i]);
				east = Math.max(east, stem.x[i]);
				north = Math.min(north, stem.z[i]);
				south = Math.max(south, stem.z[i]);
			}

			return new Box(west, east, north, south);
		}

		boolean meets(final Box other) {
			return west <= other.east && other.west <= east
					&& north <= other.south && other.north <= south;
		}
	}

	private static Crossing first(final RiverStem a, final RiverStem b, final int from) {
		PointSquares squares = new PointSquares(b.x, b.z, b.points(), SQUARE);

		for (int i = from; i < a.points() - 1; i++) {
			int found = crossing(a, i, b, squares);

			if (found >= 0) {
				return new Crossing(i, found);
			}
		}

		return null;
	}

	/** The first piece of another river that a piece of one crosses, or -1. */
	private static int crossing(
			final RiverStem a, final int piece, final RiverStem b, final PointSquares squares) {
		double reach = Math.hypot(a.x[piece + 1] - a.x[piece], a.z[piece + 1] - a.z[piece]);

		return squares.firstNear(a.x[piece], a.z[piece], reach + LONGEST_PIECE,
				j -> j < b.points() - 1 && cross(a, piece, b, j));
	}

	private static boolean cross(final RiverStem a, final int i, final RiverStem b, final int j) {
		double side0 = side(b, j, a.x[i], a.z[i]);
		double side1 = side(b, j, a.x[i + 1], a.z[i + 1]);
		double other0 = side(a, i, b.x[j], b.z[j]);
		double other1 = side(a, i, b.x[j + 1], b.z[j + 1]);

		return side0 * side1 <= 0.0 && other0 * other1 <= 0.0
				&& (side0 != side1 || other0 != other1);
	}

	/** On which side of a piece of river a point lies, by its sign. */
	private static double side(final RiverStem stem, final int i, final double x, final double z) {
		return (stem.x[i + 1] - stem.x[i]) * (z - stem.z[i])
				- (stem.z[i + 1] - stem.z[i]) * (x - stem.x[i]);
	}
}
