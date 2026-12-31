// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.Hashing;
import java.util.Arrays;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/**
 * Which way water runs from every node, and an order in which each node follows the one it
 * drains to.
 *
 * <p>Most ground runs downhill to an outlet, and the rest into pits. A pit fills until it
 * spills over its lowest pass, perhaps into another pit. {@link PitBasins} finds the levels.
 * Water then crosses each pond, and the ground falls apart into catchments that never touch
 * each other, kept as {@link Branch branches} to be worked on side by side.
 *
 * <p>The routes are the same however many threads there are.
 */
final class WaterRouting {
	/** Rows whose outlets share a block. Small, as catchments differ greatly in size. */
	private static final int BLOCK_ROWS = 8;

	/** Label of a node that runs downhill to an outlet, or is one. */
	private static final int DRAINED = -1;

	/** Label of a node no neighbour lies below, until the flood finds its way out. */
	private static final int LEVEL = -2;

	/** Groups the level ground is flooded in, side by side. */
	private static final int FLOOD_GROUPS = 32;

	/** The node each node drains to, -1 for an outlet, and the distance to it. */
	final int[] downstream;
	final double[] run;

	private final ErosionGrid grid;
	private final int size;
	private final double[] heights;
	private final boolean[] outlet;

	/** Distance to the next node along the row, and to the three nodes in the row after. */
	private final double[] toEast;
	private final double[] toSouth;
	private final double[] toSouthEast;
	private final double[] toSouthWest;

	/** The basin each node is caught in, or one of the labels above. */
	private final int[] label;

	/** The catchments of the outlets in each few rows. */
	private final Branch[] blocks;

	private final PitBasins[] pits;

	/** Number of the first basin in each block. */
	private final int[] firstBasin;

	/** One for each group of level ground. */
	private final FloodQueue[] queues = new FloodQueue[FLOOD_GROUPS];

	/** Nodes each block has yet to climb from, going up from its pits. */
	private final NodeList[] waiting;

	/** Water level, which stands above the ground in a pond. */
	private final double[] filled;

	/** @param scratch one value a node, free for other use between calls to {@link #update} */
	WaterRouting(final ErosionGrid grid, final boolean[] outlet, final double[] scratch) {
		int nodes = grid.nodes();
		this.grid = grid;
		this.size = grid.size;
		this.heights = grid.heights;
		this.outlet = outlet;
		this.filled = scratch;
		this.downstream = new int[nodes];
		this.run = new double[nodes];
		this.label = new int[nodes];
		this.toEast = new double[nodes];
		this.toSouth = new double[nodes];
		this.toSouthEast = new double[nodes];
		this.toSouthWest = new double[nodes];
		this.blocks = new Branch[(size + BLOCK_ROWS - 1) / BLOCK_ROWS];
		this.pits = new PitBasins[blocks.length];
		this.firstBasin = new int[blocks.length + 1];
		this.waiting = new NodeList[blocks.length];
		Arrays.setAll(blocks, b -> new Branch());
		Arrays.setAll(waiting, b -> new NodeList());
		Arrays.setAll(queues, g -> new FloodQueue());
		Arrays.setAll(pits, b -> new PitBasins());

		forEachRow(this::measureRow);
	}

	private void forEachRow(final IntConsumer row) {
		IntStream.range(0, size).parallel().forEach(row);
	}

	private void measureRow(final int j) {
		for (int i = 0; i < size; i++) {
			int c = j * size + i;

			if (i + 1 < size) {
				toEast[c] = grid.distance(c, c + 1);
			}

			if (j + 1 < size) {
				toSouth[c] = grid.distance(c, c + size);

				if (i + 1 < size) {
					toSouthEast[c] = grid.distance(c, c + size + 1);
				}

				if (i > 0) {
					toSouthWest[c] = grid.distance(c, c + size - 1);
				}
			}
		}
	}

	/** Works on all catchments side by side, each as one branch with its children. */
	void forEachCatchment(final Consumer<Branch> work) {
		Arrays.stream(blocks).parallel().forEach(work);
	}

	/** Finds the routes for the heights as they are now. */
	void update() {
		forEachRow(this::runDownhill);
		forEachBlock(this::findPits);

		for (int b = 0; b < blocks.length; b++) {
			firstBasin[b + 1] = firstBasin[b] + pits[b].count();
		}

		if (firstBasin[blocks.length] > 0) {
			forEachBlock(this::climbFromPits);
			forEachBlock(this::findPasses);
			double[] spill = PitBasins.spillLevels(pits, firstBasin, queues[0]);
			forEachBlock(b -> fill(b, spill));
			forEachBlock(this::crossPonds);
			IntStream.range(0, FLOOD_GROUPS).parallel().forEach(this::floodLevelGround);
		}

		forEachBlock(this::gatherBlock);
	}

	private void forEachBlock(final IntConsumer block) {
		IntStream.range(0, blocks.length).parallel().forEach(block);
	}

	private void runDownhill(final int j) {
		for (int c = j * size; c < (j + 1) * size; c++) {
			filled[c] = heights[c];
			downstream[c] = -1;
			label[c] = DRAINED;

			if (!outlet[c]) {
				chooseWayDown(c, heights);
			}
		}
	}

	/**
	 * Points a node down the steepest way there is. False if nothing around it is lower.
	 *
	 * <p>Needs no bounds check: the edge of the grid is all outlets.
	 */
	private boolean chooseWayDown(final int c, final double[] levels) {
		double level = levels[c];
		double steepest = 0.0;
		int best = -1;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			double slope = (level - levels[next(c, k)]) / distance(c, k);

			if (slope > steepest) {
				steepest = slope;
				best = k;
			}
		}

		if (best < 0) {
			return false;
		}

		downstream[c] = next(c, best);
		run[c] = distance(c, best);

		return true;
	}

	/** A neighbour of a node that is not on the edge of the grid. */
	private int next(final int c, final int k) {
		return c + Neighbours.DZ[k] * size + Neighbours.DX[k];
	}

	/** Distance to a neighbour, numbered as in {@link Neighbours}. */
	private double distance(final int c, final int k) {
		return switch (k) {
			case 0 -> toEast[c];
			case 1 -> toEast[c - 1];
			case 2 -> toSouth[c];
			case 3 -> toSouth[c - size];
			case 4 -> toSouthEast[c];
			case 5 -> toSouthWest[c - size + 1];
			case 6 -> toSouthWest[c];
			default -> toSouthEast[c - size - 1];
		};
	}

	private int firstNode(final int b) {
		return b * BLOCK_ROWS * size;
	}

	private int endNode(final int b) {
		return Math.min(size, (b + 1) * BLOCK_ROWS) * size;
	}

	/** Climbs from the outlets of a few rows to everything that drains to them. */
	private void gatherBlock(final int b) {
		Branch block = blocks[b];
		block.clear();

		for (int c = firstNode(b); c < endNode(b); c++) {
			if (outlet[c]) {
				block.startAt(c, this::addDonors);
			}
		}

		block.climb(this::addDonors);
	}

	/**
	 * Adds everything that drains to a pit, each stream to its end before the next.
	 *
	 * @param rest an empty list to work with
	 */
	private void climb(final int pit, final NodeList nodes, final NodeList rest) {
		addDonors(rest, pit);

		while (rest.size() > 0) {
			int c = rest.removeLast();
			nodes.add(c);
			addDonors(rest, c);
		}
	}

	/** The last neighbour goes in first, so that the first one is taken out first. */
	private void addDonors(final NodeList to, final int c) {
		if (isOnEdge(c)) {
			for (int k = Neighbours.COUNT - 1; k >= 0; k--) {
				int from = neighbour(c % size, c / size, k);

				if (from >= 0 && downstream[from] == c) {
					to.add(from);
				}
			}

			return;
		}

		for (int k = Neighbours.COUNT - 1; k >= 0; k--) {
			int from = next(c, k);

			if (downstream[from] == c) {
				to.add(from);
			}
		}
	}

	/** Only outlets are. */
	private boolean isOnEdge(final int c) {
		int i = c % size;

		return c < size || c >= size * (size - 1) || i == 0 || i == size - 1;
	}

	/** The node a step away, or -1 past the edge of the grid. */
	private int neighbour(final int i, final int j, final int k) {
		int a = i + Neighbours.DX[k];
		int b = j + Neighbours.DZ[k];

		return a < 0 || b < 0 || a >= size || b >= size ? -1 : b * size + a;
	}

	private void findPits(final int b) {
		pits[b].clear();

		for (int c = firstNode(b); c < endNode(b); c++) {
			if (!outlet[c] && downstream[c] < 0) {
				pits[b].addPit(c);
			}
		}
	}

	private void climbFromPits(final int b) {
		PitBasins basins = pits[b];

		for (int p = 0; p < basins.count(); p++) {
			int from = basins.start(p);
			climb(basins.nodes().get(from), basins.nodes(), waiting[b]);
			basins.end();

			for (int q = from; q < basins.nodes().size(); q++) {
				label[basins.nodes().get(q)] = firstBasin[b] + p;
			}
		}
	}

	/** Notes how high the ground is wherever a basin touches another, or drained ground. */
	private void findPasses(final int b) {
		PitBasins basins = pits[b];

		for (int p = 0; p < basins.count(); p++) {
			for (int q = basins.from(p); q < basins.to(p); q++) {
				int c = basins.nodes().get(q);

				for (int k = 0; k < Neighbours.COUNT; k++) {
					int next = next(c, k);

					if (label[next] != firstBasin[b] + p) {
						basins.addPass(label[next], Math.max(heights[c], heights[next]));
					}
				}
			}

			basins.endPasses();
		}
	}

	private void fill(final int b, final double[] spill) {
		NodeList nodes = pits[b].nodes();

		for (int q = 0; q < nodes.size(); q++) {
			int c = nodes.get(q);
			filled[c] = Math.max(heights[c], spill[label[c]]);
		}
	}

	/** Routes the ground of a block's basins over the water, but for what is level. */
	private void crossPonds(final int b) {
		NodeList nodes = pits[b].nodes();
		NodeList level = pits[b].level();

		for (int q = 0; q < nodes.size(); q++) {
			int c = nodes.get(q);

			if (!staysDry(c) && !chooseWayDown(c, filled)) {
				label[c] = LEVEL;
				level.add(c);
			}
		}

		pits[b].groupLevel(FLOOD_GROUPS, c -> floodGroup(filled[c]));
	}

	/**
	 * True where water reaches neither a node nor the one it drains to. Water only makes the
	 * other ways down less steep, so the way chosen without it still holds.
	 */
	private boolean staysDry(final int c) {
		int below = downstream[c];

		return below >= 0 && filled[c] == heights[c] && filled[below] == heights[below];
	}

	/** Which group floods the ground at a level. Any spread will do. */
	private static int floodGroup(final double level) {
		return Math.floorMod(Hashing.hash(0L, Double.doubleToLongBits(level), 0L), FLOOD_GROUPS);
	}

	/**
	 * Leads one group's level ground, mostly ponds, out the way a flood would come in.
	 *
	 * <p>A flood never leaves its level, and all ground of one level is in one group, so
	 * groups never touch the same node.
	 */
	private void floodLevelGround(final int group) {
		FloodQueue queue = queues[group];
		queue.clear();

		for (PitBasins basins : pits) {
			for (int q = basins.groupStart(group); q < basins.groupStart(group + 1); q++) {
				queueShore(basins.level().get(q), queue);
			}
		}

		while (!queue.isEmpty()) {
			int c = queue.pop();

			for (int k = 0; k < Neighbours.COUNT; k++) {
				int next = neighbour(c % size, c / size, k);

				if (next >= 0 && label[next] == LEVEL && filled[next] == filled[c]) {
					label[next] = DRAINED;
					downstream[next] = c;
					run[next] = distance(c, k);
					queue.push(filled[next], next);
				}
			}
		}
	}

	/** Queues the nodes beside level ground that stand as high as it does and have a way out. */
	private void queueShore(final int c, final FloodQueue queue) {
		for (int k = 0; k < Neighbours.COUNT; k++) {
			int next = next(c, k);

			if (label[next] != LEVEL && filled[next] == filled[c]) {
				queue.push(filled[next], next);
			}
		}
	}
}
