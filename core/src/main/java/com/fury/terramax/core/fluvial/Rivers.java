// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.LongConsumer;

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

	/** Blocks of a small stream over which its spring counts as close. */
	private static final double SPRING_BLOCKS = 12.0;

	/** Turn over that stretch that makes a tight bend. */
	private static final double TIGHT_TURN = 1.2;

	private final Map<Long, Piece[]> squares;

	/** Steep stretches by square, whose water is laid into the ground once it is finished. */
	private final Map<Long, SteepReach[]> reaches;

	/** The part of the world that pieces are sorted for. */
	record Bounds(double west, double north, double east, double south) {
		static final Bounds NONE = new Bounds(Double.NEGATIVE_INFINITY, Double.NEGATIVE_INFINITY,
				Double.POSITIVE_INFINITY, Double.POSITIVE_INFINITY);
	}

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
	 * @param footing how it goes together with the ground
	 * @param spring  how close the spring of a small stream is, from 1 right at it to 0
	 * @param head    where the large river it is part of begins, or null if that is far or in a lake
	 * @param past0   blocks from there to the upstream end
	 * @param fed     half the width of the widest large river that has joined since, or 0
	 */
	record Piece(
			double x0, double z0, double x1, double z1, double half0, double half1,
			double depth0, double depth1, double level, double drowned0, double drowned1,
			boolean atSea, boolean inLake, double fall0, double fall1, double turn0, double turn1, Brink brink, Brink lip, Footing footing,
			double spring, RiverHead head, double past0, double fed) {
		/** The same as wide as it is on the finished ground. */
		Piece grownFrom(final double startHalf) {
			double past1 = past0 + Math.hypot(x1 - x0, z1 - z0);
			double share0 = Math.min(1.0, past0 / RiverHead.GROWING);
			double share1 = Math.min(1.0, past1 / RiverHead.GROWING);
			double grown0 = Math.max(lerp(startHalf, half0, share0), Math.min(fed, half0));
			double grown1 = Math.max(lerp(startHalf, half1, share1), Math.min(fed, half1));

			return new Piece(x0, z0, x1, z1, grown0, grown1,
					depth0 * Math.min(1.0, grown0 / half0), depth1 * Math.min(1.0, grown1 / half1),
					level, drowned0, drowned1, atSea, inLake, fall0, fall1, turn0, turn1, brink, lip, footing,
					spring, head, past0, fed);
		}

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

	private Rivers(final Map<Long, Piece[]> squares, final Map<Long, SteepReach[]> reaches) {
		this.squares = squares;
		this.reaches = reaches;
	}

	static double valley(final double half) {
		return Math.max(LEAST_VALLEY, VALLEY_WIDTHS * 2.0 * half);
	}

	/** Sorts the shaped rivers that a point of a square can lie beside. Small streams are left out. */
	static Rivers of(
			final RiverTree tree, final double originX, final double originZ,
			final double side) {
		Bounds bounds = new Bounds(originX, originZ, originX + side, originZ + side);
		List<List<Piece>> all = new ArrayList<>();
		Map<Long, List<SteepReach>> steep = new HashMap<>();
		Map<RiverStem, List<SteepReach>> reachesOf = new IdentityHashMap<>();

		Map<RiverStem, Footing[]> footings = new IdentityHashMap<>();
		tree.stems().forEach(stem -> footings.put(stem, RiverReaches.of(stem)));
		Map<RiverStem, double[]> fedBy = fed(footings);

		for (RiverStem stem : tree.stems()) {
			Footing[] footing = footings.get(stem);
			double[] fed = fedBy.get(stem);
			RiverHead head = RiverReaches.headOf(stem, footing, fed);
			int first = head == null ? 0 : RiverReaches.first(footing);
			double[] along = RiverStem.lengths(stem.x, stem.z);
			all.add(pieces(stem, footing, head, -along[first], fed));

			for (int i = 0; i < footing.length - 1; i++) {
				int from = i;

				while (i < footing.length - 1 && footing[i] == Footing.CUTS) {
					i++;
				}

				if (i > from) {
					SteepReach reach = new SteepReach(stem, from, i, head, along[from] - along[first], fed[from]);
					reachesOf.computeIfAbsent(stem, key -> new ArrayList<>()).add(reach);
					Set<Long> beside = new HashSet<>();

					for (int k = from; k < i; k++) {
						forEachSquare(Math.min(stem.x[k], stem.x[k + 1]), Math.min(stem.z[k], stem.z[k + 1]),
								Math.max(stem.x[k], stem.x[k + 1]), Math.max(stem.z[k], stem.z[k + 1]),
								REACH + Math.max(stem.half[k], stem.half[k + 1]), bounds, beside::add);
					}

					beside.forEach(square ->
							steep.computeIfAbsent(square, key -> new ArrayList<>()).add(reach));
				}
			}
		}

		joinSteep(reachesOf);
		Map<Long, SteepReach[]> reaches = HashMap.newHashMap(steep.size());
		steep.forEach((key, found) -> reaches.put(key, found.toArray(SteepReach[]::new)));

		return new Rivers(sorted(all, bounds), reaches);
	}

	/** Half the width of the widest large river that has joined each river by each of its points, or 0. */
	private static Map<RiverStem, double[]> fed(final Map<RiverStem, Footing[]> footings) {
		Map<RiverStem, double[]> fed = new IdentityHashMap<>();
		footings.keySet().forEach(stem -> fed.put(stem, new double[stem.points()]));
		footings.forEach((stem, footing) -> {
			double[] into = stem.into == null ? null : fed.get(stem.into);

			if (into != null && footing[stem.points() - 2] != null) {
				into[stem.joinAt] = Math.max(into[stem.joinAt], stem.half[stem.points() - 1]);
			}
		});

		for (double[] joined : fed.values()) {
			for (int i = 1; i < joined.length; i++) {
				joined[i] = Math.max(joined[i], joined[i - 1]);
			}
		}

		return fed;
	}

	private static void joinSteep(final Map<RiverStem, List<SteepReach>> reachesOf) {
		reachesOf.forEach((stem, reaches) -> {
			SteepReach last = reaches.getLast();

			if (stem.into != null && last.covers(stem.points() - 2)) {
				reachesOf.getOrDefault(stem.into, List.of()).stream()
						.filter(other -> other.covers(stem.joinAt)).findFirst()
						.ifPresent(last::endIn);
			}
		});
	}

	/** Pieces by each square of the bounds that a place beside them can lie in. */
	static Map<Long, Piece[]> sorted(final List<List<Piece>> rivers, final Bounds bounds) {
		Map<Long, List<Piece>> sorted = new HashMap<>();

		for (List<Piece> river : rivers) {
			for (Piece piece : river) {
				forEachSquare(Math.min(piece.x0, piece.x1), Math.min(piece.z0, piece.z1),
						Math.max(piece.x0, piece.x1), Math.max(piece.z0, piece.z1),
						piece.reach() + Math.max(piece.half0, piece.half1), bounds,
						square -> sorted.computeIfAbsent(square, key -> new ArrayList<>()).add(piece));
			}
		}

		Map<Long, Piece[]> squares = HashMap.newHashMap(sorted.size());
		sorted.forEach((key, pieces) -> squares.put(key, pieces.toArray(Piece[]::new)));

		return squares;
	}

	private static void forEachSquare(
			final double west, final double north, final double east, final double south,
			final double reach, final Bounds bounds, final LongConsumer action) {
		long lastX = square(Math.min(bounds.east, east + reach));
		long lastZ = square(Math.min(bounds.south, south + reach));

		for (long z = square(Math.max(bounds.north, north - reach)); z <= lastZ; z++) {
			for (long x = square(Math.max(bounds.west, west - reach)); x <= lastX; x++) {
				action.accept(FlowLattice.worldCell(x, z));
			}
		}
	}

	private static long square(final double at) {
		return (long) Math.floor(at / SQUARE);
	}

	static long squareAt(final double x, final double z) {
		return FlowLattice.worldCell(square(x), square(z));
	}

	/**
	 * @param footing of the piece that starts at each point, null for those to leave out
	 * @param head    where the river begins, or null if it is a small stream or comes out of a lake
	 * @param past    blocks from there to the first point, negative if it lies before it
	 * @param fed     half the width of the widest large river that has joined by each point, or 0
	 */
	static List<Piece> pieces(
			final RiverStem stem, final Footing[] footing, final RiverHead head, final double past,
			final double[] fed) {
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
			if (footing[i] == null || lost[i] && lost[i + 1]) {
				continue;
			}

			pieces.add(new Piece(stem.x[i], stem.z[i], stem.x[i + 1], stem.z[i + 1],
					stem.half[i], stem.half[i + 1],
					RiverSize.depth(stem.flow[i]), RiverSize.depth(stem.flow[i + 1]),
					level, drowned(stem, i, level), drowned(stem, i + 1, level),
					isAtSea(stem, level), isOpenWater(stem, i) && isOpenWater(stem, i + 1),
					fall[i], fall[i + 1], turn[i], turn[i + 1], brink, lips[i], footing[i],
					stem.isStream() ? Math.max(0.0, 1.0 - along[i] / SPRING_BLOCKS) : 0.0,
					past + along[i] < RiverHead.GROWING ? head : null, past + along[i], fed[i]));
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
		double reach = BEND_WIDTHS * stem.widthAt(i);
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
		return squares.get(squareAt(x, z));
	}

	/** The steep stretches that may lie beside a place, or null where there are none. */
	SteepReach[] reachesNear(final double x, final double z) {
		return reaches.get(squareAt(x, z));
	}
}
