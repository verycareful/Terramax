// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The finished rivers of one tree within a square of the world, sorted so that a column finds
 * those beside it.
 */
final class Rivers {
	/** Blocks past its bank at which a river is still found. */
	static final double REACH = 64.0;

	/** Blocks along the side of the squares that pieces are sorted into. */
	private static final double SQUARE = 64.0;

	/** Width of the slope from a drowned river up to the ground beside it, in widths and at least. */
	private static final double VALLEY_WIDTHS = 1.5;
	private static final double LEAST_VALLEY = 10.0;

	/** Deepest that a drowned river lies under the sea, in depths. */
	private static final double DROWNED_DEPTHS = 3.0;

	/** Blocks up and down the river in which a step still makes the water fast, less the further it is. */
	private static final double FALL_BLOCKS = 100.0;

	/** Most that one step counts for. Under a tall fall the water is no faster further on than under a low one. */
	private static final double MOST_STEP = 2.0;

	/** Widths up and down the river that its bend is measured over. */
	private static final double BEND_WIDTHS = 1.5;

	/** Widths below a fall in which the river's round ends could still reach above it. */
	private static final double BRINK_WIDTHS = 1.0;

	/** Blocks above a fall in which the river's banks could reach past it, besides a width. */
	private static final double LIP_BLOCKS = 32.0;

	/** Least drop of a fall that runs free. The banks of a lower step hold the water in on both sides of it. */
	private static final double FREE_FALL = 8.0;

	/** Turn over that stretch that makes a tight bend. */
	private static final double TIGHT_TURN = 1.2;

	private final Map<Long, Piece[]> squares;

	/**
	 * A straight piece of a river, from its upstream end to its downstream one.
	 *
	 * @param half0   half the width at the upstream end
	 * @param level   water level all along
	 * @param drowned height of the bed where the sea has flooded it, or 0 where it has not
	 * @param atSea   whether the sea has flooded it, so that its water needs no banks
	 * @param inLake  whether it lies in a lake, which has a shore of its own
	 * @param brink   the fall this piece lies right under, or null
	 * @param fall0   blocks its water falls per block at the upstream end
	 * @param lip     the tall fall this piece runs up to, or null. Nothing of it reaches past
	 * @param turn0   how sharply the river bends there, from 0 to 1, positive if its inside lies
	 *                where positive offsets do
	 */
	record Piece(
			double x0, double z0, double x1, double z1, double half0, double half1,
			double depth0, double depth1, double level, double drowned0, double drowned1,
			boolean atSea, boolean inLake, double fall0, double fall1, double turn0, double turn1, Brink brink, Brink lip) {
		boolean isDrowned() {
			return drowned0 < 0.0 || drowned1 < 0.0;
		}

		/** Blocks past the bank at which this piece has a say. */
		double reach() {
			return isDrowned() ? Math.max(REACH, valley(Math.max(half0, half1))) : REACH;
		}

		/** How far along the piece the point nearest to a place lies, from 0 to 1. */
		double along(final double x, final double z) {
			double dx = x1 - x0;
			double dz = z1 - z0;
			double lengthSquared = dx * dx + dz * dz;

			return lengthSquared == 0.0 ? 0.0
					: Math.clamp(((x - x0) * dx + (z - z0) * dz) / lengthSquared, 0.0, 1.0);
		}

		double distance(final double x, final double z, final double t) {
			double dx = x - lerp(x0, x1, t);
			double dz = z - lerp(z0, z1, t);

			return Math.sqrt(dx * dx + dz * dz);
		}

		/** Positive on one side of the river, negative on the other. */
		double side(final double x, final double z) {
			return Math.signum((x1 - x0) * (z - z0) - (z1 - z0) * (x - x0));
		}
	}

	/** The line a river falls over: a point of it, the way the water goes, and its level below. */
	record Brink(double x, double z, double alongX, double alongZ, double foot) {
		/** Blocks past the line, negative above the fall. */
		double past(final double atX, final double atZ) {
			return (atX - x) * alongX + (atZ - z) * alongZ;
		}
	}

	private Rivers(final Map<Long, Piece[]> squares) {
		this.squares = squares;
	}

	static double valley(final double half) {
		return Math.max(LEAST_VALLEY, VALLEY_WIDTHS * 2.0 * half);
	}

	/** Sorts the shaped rivers that a point of a square can lie beside. */
	static Rivers of(
			final RiverTree tree, final double originX, final double originZ,
			final double side) {
		Map<Long, List<Piece>> sorted = new HashMap<>();

		for (RiverStem stem : tree.stems()) {
			for (Piece piece : pieces(stem)) {
				double reach = piece.reach() + Math.max(piece.half0, piece.half1);
				double west = Math.max(originX, Math.min(piece.x0, piece.x1) - reach);
				double east = Math.min(originX + side, Math.max(piece.x0, piece.x1) + reach);
				double north = Math.max(originZ, Math.min(piece.z0, piece.z1) - reach);
				double south = Math.min(originZ + side, Math.max(piece.z0, piece.z1) + reach);

				if (west > east || north > south) {
					continue;
				}

				for (long z = square(north); z <= square(south); z++) {
					for (long x = square(west); x <= square(east); x++) {
						sorted.computeIfAbsent(FlowLattice.worldCell(x, z), k -> new ArrayList<>())
								.add(piece);
					}
				}
			}
		}

		Map<Long, Piece[]> squares = HashMap.newHashMap(sorted.size());
		sorted.forEach((key, pieces) -> squares.put(key, pieces.toArray(Piece[]::new)));

		return new Rivers(squares);
	}

	private static long square(final double at) {
		return (long) Math.floor(at / SQUARE);
	}

	static List<Piece> pieces(final RiverStem stem) {
		List<Piece> pieces = new ArrayList<>(stem.points() - 1);
		double[] along = RiverStem.lengths(stem.x, stem.z);
		double[] fall = falls(stem, along);
		double[] turn = turns(stem, along);
		Brink[] lips = lips(stem, along);
		boolean[] lost = lostInLakes(stem);
		Brink brink = null;
		double fellAt = 0.0;

		for (int i = 0; i < stem.points() - 1; i++) {
			// The water falls at the start of a piece, but not before it has left a lake.
			double level = levelOf(stem, i);

			if (i > 0 && level < levelOf(stem, i - 1)) {
				brink = brink(stem, i);
				fellAt = along[i];
			} else if (brink != null && along[i] - fellAt > BRINK_WIDTHS * 2.0 * stem.half[i]) {
				brink = null;
			}

			// Past the place where their floors meet there is only the lake.
			if (lost[i] && lost[i + 1]) {
				continue;
			}

			pieces.add(new Piece(stem.x[i], stem.z[i], stem.x[i + 1], stem.z[i + 1],
					stem.half[i], stem.half[i + 1],
					RiverSize.depth(stem.flow[i]), RiverSize.depth(stem.flow[i + 1]),
					level, drowned(stem, i, level), drowned(stem, i + 1, level),
					isAtSea(stem, level), isOpenWater(stem, i) && isOpenWater(stem, i + 1),
					fall[i], fall[i + 1], turn[i], turn[i + 1], brink, lips[i]));
		}

		return pieces;
	}

	private static boolean isOpenWater(final RiverStem stem, final int i) {
		return stem.inLake[i] && !stem.strait[i];
	}

	/**
	 * The points where a river has no bed of its own: in a lake, between where its floor first meets
	 * that of the lake and where it leaves it again. It crosses a lake that is nowhere so deep in full.
	 */
	private static boolean[] lostInLakes(final RiverStem stem) {
		boolean[] lost = new boolean[stem.points()];
		int i = 0;

		while (i < lost.length) {
			if (!isOpenWater(stem, i)) {
				i++;
				continue;
			}

			int from = -1;
			int to = -1;

			for (; i < lost.length && isOpenWater(stem, i); i++) {
				if (stem.floorsMeet[i]) {
					from = from < 0 ? i : from;
					to = i;
				}
			}

			// A river that ends in the lake never leaves it.
			if (from >= 0) {
				Arrays.fill(lost, from, i == lost.length ? i : to + 1, true);
			}
		}

		return lost;
	}

	/** Water level of the piece from one point to the next. */
	private static double levelOf(final RiverStem stem, final int i) {
		return stem.inLake[i] ? stem.level[i] : stem.level[i + 1];
	}

	/** The next tall fall below each piece, or null if none is near. */
	private static Brink[] lips(final RiverStem stem, final double[] along) {
		Brink[] lips = new Brink[along.length - 1];
		Brink next = null;
		double fallsAt = 0.0;

		for (int i = lips.length - 1; i >= 0; i--) {
			if (next != null && fallsAt - along[i + 1] < LIP_BLOCKS + 2.0 * stem.half[i]) {
				lips[i] = next;
			}

			if (i > 0 && levelOf(stem, i - 1) - levelOf(stem, i) >= FREE_FALL) {
				next = brink(stem, i);
				fallsAt = along[i];
			}
		}

		return lips;
	}

	private static Brink brink(final RiverStem stem, final int i) {
		double alongX = stem.x[i + 1] - stem.x[i - 1];
		double alongZ = stem.z[i + 1] - stem.z[i - 1];
		double length = Math.max(1e-9, Math.hypot(alongX, alongZ));

		return new Brink(stem.x[i], stem.z[i], alongX / length, alongZ / length, levelOf(stem, i));
	}

	private static boolean isAtSea(final RiverStem stem, final double level) {
		return stem.reachesSea && level <= stem.restLevel;
	}

	private static double drowned(final RiverStem stem, final int i, final double level) {
		return !isAtSea(stem, level) ? 0.0
				: Math.min(0.0, Math.max(stem.bed[i], -DROWNED_DEPTHS * RiverSize.depth(stem.flow[i])));
	}

	/** Blocks the water falls per block at each point, the nearest steps counting most. */
	private static double[] falls(final RiverStem stem, final double[] along) {
		double[] falls = new double[along.length];

		for (int step = 0; step < along.length - 1; step++) {
			double drop = Math.min(MOST_STEP, stem.level[step] - stem.level[step + 1]);

			if (drop <= 0.0) {
				continue;
			}

			for (int i = step; i >= 0 && along[step] - along[i] < FALL_BLOCKS; i--) {
				falls[i] += share(drop, along[step] - along[i]);
			}

			for (int i = step + 1; i < along.length && along[i] - along[step] < FALL_BLOCKS; i++) {
				falls[i] += share(drop, along[i] - along[step]);
			}
		}

		return falls;
	}

	private static double share(final double drop, final double away) {
		return drop * (1.0 - away / FALL_BLOCKS) / FALL_BLOCKS;
	}

	private static double[] turns(final RiverStem stem, final double[] along) {
		double[] turns = new double[along.length];

		// A river's ends have no bend.
		for (int i = 1; i < along.length - 1; i++) {
			turns[i] = turn(stem, along, i);
		}

		return turns;
	}

	private static double turn(final RiverStem stem, final double[] along, final int i) {
		double reach = BEND_WIDTHS * RiverSize.width(stem.flow[i]);
		int from = i;
		int to = i;

		while (from > 0 && along[i] - along[from] < reach) {
			from--;
		}

		while (to < stem.points() - 1 && along[to] - along[i] < reach) {
			to++;
		}

		double inX = stem.x[i] - stem.x[from];
		double inZ = stem.z[i] - stem.z[from];
		double outX = stem.x[to] - stem.x[i];
		double outZ = stem.z[to] - stem.z[i];

		return Math.clamp(Math.atan2(inX * outZ - inZ * outX, inX * outX + inZ * outZ)
				/ TIGHT_TURN, -1.0, 1.0);
	}

	/** The pieces that may lie beside a place, or null where there are none. */
	Piece[] near(final double x, final double z) {
		return squares.get(FlowLattice.worldCell(square(x), square(z)));
	}
}
