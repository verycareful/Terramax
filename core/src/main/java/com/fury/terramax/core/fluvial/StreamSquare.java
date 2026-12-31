// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.fluvial.Rivers.Piece;
import com.fury.terramax.core.util.GradientNoise2D;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/**
 * The small streams of a square of the world, found where rain gathers on the finished ground.
 *
 * <p>The rain is followed over a wide margin too, so that the squares on both sides of an edge find
 * the same streams there. A column belongs to one square alone.
 */
final class StreamSquare {
	/** Side of a square in blocks, and how much further the rain is followed on each side. */
	static final double SIDE = 1_024.0;
	static final double MARGIN = 768.0;

	/** Blocks between the nodes the rain is followed over. */
	private static final double CELL = 4.0;

	/** Water from which on it shows as a stream. */
	static final double LEAST_FLOW = 0.0002;

	/** Blocks under which a stream is too short to show. */
	private static final double LEAST_LENGTH = 40.0;

	/** Rounds of evening out that take the grid out of a stream's course. */
	private static final int SMOOTHING = 3;

	/** Furthest that bends carry a stream from where the water gathers. */
	private static final double BEND_ROOM = 28.0;

	/** Blocks between the heights that hold a bending stream back. */
	private static final double BANK_CELL = 4.0;

	/** Half the width of the thinnest stream. Blocks of a thinner one would touch at corners only. */
	static final double LEAST_HALF = 0.71;

	/** How unequal a stream's width is, and the blocks over which it changes. */
	private static final double WIDTH_RANGE = 0.45;
	private static final double WIDTH_BLOCKS = 14.0;

	private static final long SALT_WIDTH = 0x59F111F1B605D019L;

	private final long seed;
	private final GradientNoise2D uneven;
	private final StreamMap map;
	private final WornGround ground;
	private final long firstX;
	private final long firstZ;
	private final int size;

	private StreamSquare(final long seed, final StreamMap map, final WornGround ground, final long x, final long z) {
		this.seed = seed;
		this.uneven = new GradientNoise2D(seed ^ SALT_WIDTH);
		this.map = map;
		this.ground = ground;
		this.firstX = Math.round((x * SIDE - MARGIN) / CELL);
		this.firstZ = Math.round((z * SIDE - MARGIN) / CELL);
		this.size = (int) Math.round((SIDE + 2.0 * MARGIN) / CELL) + 1;
	}

	/**
	 * Finds the streams of a square. Takes seconds once its ground is solved.
	 *
	 * @param x number of the square, counted from the world's origin
	 * @return their pieces, as {@link Rivers#sorted} gives them
	 */
	static Map<Long, Piece[]> solve(
			final long seed, final StreamMap map, final WornGround ground, final long x, final long z) {
		ground.await(x * SIDE - MARGIN, z * SIDE - MARGIN, (x + 1) * SIDE + MARGIN, (z + 1) * SIDE + MARGIN);
		StreamSquare square = new StreamSquare(seed, map, ground, x, z);
		List<RiverStem> streams = square.trace();

		return Rivers.sorted(streams.stream().map(stem -> Rivers.pieces(stem, SunkLevels.footing(stem, stem.into), null, 0.0, new double[stem.points()])).toList(),
				new Rivers.Bounds(x * SIDE, z * SIDE, (x + 1) * SIDE, (z + 1) * SIDE));
	}

	private double worldX(final int c) {
		return (firstX + c % size) * CELL;
	}

	private double worldZ(final int c) {
		return (firstZ + c / size) * CELL;
	}

	private List<RiverStem> trace() {
		double[] heights = new double[size * size];
		boolean[] ends = new boolean[heights.length];
		IntStream.range(0, heights.length).parallel().forEach(c -> {
			heights[c] = ground.heightAt(worldX(c), worldZ(c));
			ends[c] = map.waterAt(worldX(c), worldZ(c), heights[c]) != StreamMap.NO_WATER;
		});

		RainRouting routing = new RainRouting(seed, firstX, firstZ, size, heights, ends);
		double[] flow = routing.gather(map.runoff(firstX * CELL, firstZ * CELL, size, CELL));
		boolean[] wet = new boolean[flow.length];

		for (int c = 0; c < wet.length; c++) {
			wet[c] = flow[c] >= LEAST_FLOW && !ends[c] && routing.downstream[c] >= 0;
		}

		return shape(stems(routing, flow, wet, heights));
	}

	/** Every stream from its spring to its end, by how many others its water passes through. */
	private List<List<RiverStem>> stems(
			final RainRouting routing, final double[] flow, final boolean[] wet, final double[] heights) {
		int[] mainAbove = new int[flow.length];
		Arrays.fill(mainAbove, -1);

		for (int c = 0; c < flow.length; c++) {
			int below = wet[c] ? routing.downstream[c] : -1;

			if (below >= 0 && (mainAbove[below] < 0 || flow[c] > flow[mainAbove[below]])) {
				mainAbove[below] = c;
			}
		}

		Map<Integer, RiverStem> through = new HashMap<>();
		Map<RiverStem, Integer> rankOf = new HashMap<>();
		Map<Integer, Integer> pointAt = new HashMap<>();
		List<List<RiverStem>> ranks = new ArrayList<>();

		for (int c : routing.upward) {
			int below = routing.downstream[c];

			if (!wet[c] || wet[below] && mainAbove[below] == c) {
				continue;
			}

			List<Integer> path = new ArrayList<>(List.of(below));

			for (int above = c; above >= 0; above = mainAbove[above]) {
				path.add(above);
			}

			RiverStem into = through.get(below);

			// What a stream too short to show would join has been left out with it.
			if (path.size() * CELL < LEAST_LENGTH || wet[below] && into == null) {
				continue;
			}

			RiverStem stem = stem(path.reversed(), flow, heights, into == null);
			stem.into = into;
			stem.joinAt = into == null ? 0 : pointAt.get(below);
			int rank = into == null ? 0 : rankOf.get(into) + 1;
			rankOf.put(stem, rank);

			for (int i = 1; i < path.size(); i++) {
				through.put(path.get(i), stem);
				pointAt.put(path.get(i), path.size() - 1 - i);
			}

			while (ranks.size() <= rank) {
				ranks.add(new ArrayList<>());
			}

			ranks.get(rank).add(stem);
		}

		return ranks;
	}

	/** @param endsInRiver whether it runs into something other than a small stream */
	private RiverStem stem(
			final List<Integer> path, final double[] flow, final double[] heights, final boolean endsInRiver) {
		int last = path.getLast();
		// A large river may be narrower than the water the rain was followed to.
		double[] middle = endsInRiver ? map.middleOfGrowing(worldX(last), worldZ(last)) : null;
		int points = path.size() + (middle == null ? 0 : 1);
		double[] x = new double[points];
		double[] z = new double[points];
		double[] water = new double[points];
		double[] bed = new double[points];

		for (int i = 0; i < points; i++) {
			int c = path.get(Math.min(i, path.size() - 1));
			x[i] = worldX(c);
			z[i] = worldZ(c);
			// The last node holds the water of whatever the stream runs into.
			water[i] = i >= path.size() - 1 ? water[i - 1] : flow[c];
			bed[i] = i == 0 ? heights[c] : Math.min(bed[i - 1], heights[c]);
		}

		if (middle != null) {
			x[points - 1] = middle[0];
			z[points - 1] = middle[1];
		}

		int spring = path.getFirst();

		return RiverStem.traced(FlowLattice.worldCell(firstX + spring % size, firstZ + spring / size),
				smooth(x), smooth(z), water, bed, BEND_ROOM);
	}

	private static double[] smooth(final double[] values) {
		double[] from = values;

		for (int round = 0; round < SMOOTHING; round++) {
			double[] to = from.clone();

			for (int i = 1; i < to.length - 1; i++) {
				to[i] = (from[i - 1] + 2.0 * from[i] + from[i + 1]) / 4.0;
			}

			from = to;
		}

		return from;
	}

	/** Bends the streams and lays them into the ground, each after the one it runs into. */
	private List<RiverStem> shape(final List<List<RiverStem>> ranks) {
		NearGround banks = new NearGround(ground, BANK_CELL);
		List<RiverStem> finished = new ArrayList<>();

		for (List<RiverStem> rank : ranks) {
			rank.parallelStream().forEach(stem -> {
				if (stem.into != null) {
					stem.endAtNearest(stem.into);
				}

				new RiverBends(seed, stem, banks).run();
			});
			int first = finished.size();
			RiverCrossings.endWhereMeeting(rank, finished);
			// In order, as one may end in another that was finished before it.
			finished.subList(first, finished.size()).forEach(this::lay);
		}

		return finished;
	}

	private void lay(final RiverStem stem) {
		int points = stem.points();
		stem.half = new double[points];
		Arrays.setAll(stem.half, i -> Math.max(LEAST_HALF, stem.widthAt(i) / 2.0 * (1.0 + WIDTH_RANGE
				* uneven.sample(stem.x[i] / WIDTH_BLOCKS, stem.z[i] / WIDTH_BLOCKS))));
		stem.inLake = new boolean[points];
		stem.strait = new boolean[points];
		stem.floorsMeet = new boolean[points];
		stem.refine(SunkLevels.SPACING);
		stem.level = levels(stem);
	}

	private double[] levels(final RiverStem stem) {
		if (stem.into != null) {
			return SunkLevels.into(stem, ground, Double.POSITIVE_INFINITY, stem.into);
		}

		double x = stem.x[stem.points() - 1];
		double z = stem.z[stem.points() - 1];

		return SunkLevels.of(stem, ground, Double.POSITIVE_INFINITY, map.waterAt(x, z, ground.heightAt(x, z)));
	}
}
