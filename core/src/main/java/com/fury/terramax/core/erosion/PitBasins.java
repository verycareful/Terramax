// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.Arrays;
import java.util.function.IntUnaryOperator;

/** The basins of the pits in one block of rows, and the passes that lead out of them. */
final class PitBasins {
	/** Basin number standing for ground that drains. */
	private static final int OUTSIDE = -1;

	private final NodeList pits = new NodeList();

	/** The nodes of every basin, one basin after another. */
	private final NodeList nodes = new NodeList();
	private NodeList level = new NodeList();

	/** The next {@link #level}, kept to be used again. */
	private NodeList spare = new NodeList();

	/** Where each group begins in the level nodes, then where the last one ends. */
	private int[] groupStarts = new int[1];

	/** End of each basin's nodes, and of its passes. */
	private final NodeList nodeEnds = new NodeList();
	private final NodeList passEnds = new NodeList();

	/** The basin on the other side of each pass, and the height of the pass. */
	private final NodeList beyond = new NodeList();
	private double[] heights = new double[256];

	void clear() {
		pits.clear();
		nodes.clear();
		level.clear();
		nodeEnds.clear();
		passEnds.clear();
		beyond.clear();
	}

	int count() {
		return pits.size();
	}

	NodeList nodes() {
		return nodes;
	}

	/** Nodes with nothing lower around them once the ponds are full. */
	NodeList level() {
		return level;
	}

	/** Sorts the level nodes into groups. */
	void groupLevel(final int groups, final IntUnaryOperator groupOf) {
		int[] starts = new int[groups + 1];

		for (int q = 0; q < level.size(); q++) {
			starts[groupOf.applyAsInt(level.get(q)) + 1]++;
		}

		for (int g = 0; g < groups; g++) {
			starts[g + 1] += starts[g];
		}

		int[] next = starts.clone();
		spare.resize(level.size());

		for (int q = 0; q < level.size(); q++) {
			int c = level.get(q);
			spare.set(next[groupOf.applyAsInt(c)]++, c);
		}

		NodeList sorted = spare;
		spare = level;
		level = sorted;
		groupStarts = starts;
	}

	int groupStart(final int group) {
		return groupStarts[group];
	}

	void addPit(final int node) {
		pits.add(node);
	}

	/** Begins the nodes of a basin with its pit. Returns where they begin. */
	int start(final int basin) {
		nodes.add(pits.get(basin));

		return nodes.size() - 1;
	}

	/** Ends the nodes of the basin begun last. */
	void end() {
		nodeEnds.add(nodes.size());
	}

	int from(final int basin) {
		return basin == 0 ? 0 : nodeEnds.get(basin - 1);
	}

	int to(final int basin) {
		return nodeEnds.get(basin);
	}

	private int firstPass(final int basin) {
		return basin == 0 ? 0 : passEnds.get(basin - 1);
	}

	/** Adds a pass out of the basin being worked on. */
	void addPass(final int basin, final double height) {
		int count = beyond.size();

		if (count > firstPass(passEnds.size()) && beyond.get(count - 1) == basin) {
			heights[count - 1] = Math.min(heights[count - 1], height);

			return;
		}

		if (count == heights.length) {
			heights = Arrays.copyOf(heights, 2 * count);
		}

		heights[count] = height;
		beyond.add(basin);
	}

	/** Ends the passes of the basin being worked on. */
	void endPasses() {
		passEnds.add(beyond.size());
	}

	/**
	 * The level at which each basin spills toward an outlet: the highest pass on the way out
	 * whose highest pass is lowest.
	 *
	 * @param first number of the first basin in each block, then the number of basins
	 */
	static double[] spillLevels(
			final PitBasins[] blocks, final int[] first, final FloodQueue queue) {
		int count = first[blocks.length];
		double[] spill = new double[count];
		int[] block = new int[count];
		boolean[] done = new boolean[count];
		Arrays.fill(spill, Double.POSITIVE_INFINITY);
		queue.clear();

		for (int b = 0; b < blocks.length; b++) {
			for (int p = 0; p < blocks[b].count(); p++) {
				int basin = first[b] + p;
				block[basin] = b;
				double out = blocks[b].lowestPassOutside(p);

				if (out < spill[basin]) {
					spill[basin] = out;
					queue.push(out, basin);
				}
			}
		}

		while (!queue.isEmpty()) {
			int basin = queue.pop();

			if (done[basin]) {
				continue;
			}

			done[basin] = true;
			PitBasins from = blocks[block[basin]];
			int p = basin - first[block[basin]];

			for (int q = from.firstPass(p); q < from.passEnds.get(p); q++) {
				int next = from.beyond.get(q);

				if (next == OUTSIDE) {
					continue;
				}

				double through = Math.max(spill[basin], from.heights[q]);

				if (through < spill[next]) {
					spill[next] = through;
					queue.push(through, next);
				}
			}
		}

		return spill;
	}

	private double lowestPassOutside(final int basin) {
		double lowest = Double.POSITIVE_INFINITY;

		for (int q = firstPass(basin); q < passEnds.get(basin); q++) {
			if (beyond.get(q) == OUTSIDE) {
				lowest = Math.min(lowest, heights[q]);
			}
		}

		return lowest;
	}
}
