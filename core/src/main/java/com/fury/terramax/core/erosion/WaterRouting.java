package com.fury.terramax.core.erosion;

import java.util.Arrays;
import java.util.function.IntConsumer;
import java.util.stream.IntStream;

/**
 * Which way water runs from every node, and an order in which each node follows the one it
 * drains to.
 *
 * <p>Most ground runs downhill to an outlet, and the rest into pits. A pit fills until it
 * spills over its lowest pass, perhaps into another pit. {@link PitBasins} finds the levels.
 * Water then crosses each pond, and the ground falls apart into catchments that never touch
 * each other, kept in blocks to be worked on side by side.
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

	/** Catchments that run to an outlet, each node after the one it drains to. */
	private final NodeList[] blocks;

	private final PitBasins[] pits;

	/** Number of the first basin in each block. */
	private final int[] firstBasin;
	private final FloodQueue queue = new FloodQueue();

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
		this.blocks = new NodeList[(size + BLOCK_ROWS - 1) / BLOCK_ROWS];
		this.pits = new PitBasins[blocks.length];
		this.firstBasin = new int[blocks.length + 1];
		Arrays.setAll(blocks, b -> new NodeList());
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

	int blockCount() {
		return blocks.length;
	}

	/** Catchments that never drain into another block. */
	NodeList block(final int b) {
		return blocks[b];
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
			double[] spill = PitBasins.spillLevels(pits, firstBasin, queue);
			forEachBlock(b -> fill(b, spill));
			forEachBlock(this::crossPonds);
			floodLevelGround();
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
		double length = 0.0;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			int next = c + Neighbours.DZ[k] * size + Neighbours.DX[k];
			double fall = level - levels[next];

			if (fall > 0.0) {
				double blocksAway = distance(c, k);
				double slope = fall / blocksAway;

				if (slope > steepest) {
					steepest = slope;
					best = next;
					length = blocksAway;
				}
			}
		}

		if (best < 0) {
			return false;
		}

		downstream[c] = best;
		run[c] = length;

		return true;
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
		NodeList block = blocks[b];
		block.clear();

		for (int c = firstNode(b); c < endNode(b); c++) {
			if (outlet[c]) {
				int next = block.size();
				addDonors(c, block);
				climb(block, next);
			}
		}
	}

	/** Adds everything that drains to the nodes of a list from {@code next} on. */
	private void climb(final NodeList nodes, final int next) {
		for (int q = next; q < nodes.size(); q++) {
			addDonors(nodes.get(q), nodes);
		}
	}

	private void addDonors(final int c, final NodeList block) {
		int i = c % size;
		int j = c / size;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			int from = neighbour(i, j, k);

			if (from >= 0 && downstream[from] == c) {
				block.add(from);
			}
		}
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
			climb(basins.nodes(), from);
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
					int next = c + Neighbours.DZ[k] * size + Neighbours.DX[k];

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

			if (!chooseWayDown(c, filled)) {
				label[c] = LEVEL;
				level.add(c);
			}
		}
	}

	/** Leads level ground, mostly ponds, out the way a flood would come in. */
	private void floodLevelGround() {
		queue.clear();

		for (PitBasins basins : pits) {
			for (int q = 0; q < basins.level().size(); q++) {
				queueShore(basins.level().get(q));
			}
		}

		while (!queue.isEmpty()) {
			int c = queue.pop();

			for (int k = 0; k < Neighbours.COUNT; k++) {
				int next = neighbour(c % size, c / size, k);

				if (next >= 0 && label[next] == LEVEL && filled[next] == filled[c]) {
					label[next] = DRAINED;
					downstream[next] = c;
					run[next] = grid.distance(c, next);
					queue.push(filled[next], next);
				}
			}
		}
	}

	/** Queues the nodes beside level ground that stand as high as it does and have a way out. */
	private void queueShore(final int c) {
		for (int k = 0; k < Neighbours.COUNT; k++) {
			int next = c + Neighbours.DZ[k] * size + Neighbours.DX[k];

			if (label[next] != LEVEL && filled[next] == filled[c]) {
				queue.push(filled[next], next);
			}
		}
	}
}
