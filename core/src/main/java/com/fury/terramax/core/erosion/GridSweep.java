// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.stream.IntStream;

/** Carries values from node to node across a whole square grid. */
final class GridSweep {
	/** Two passes each way carry a distance around the bends a river makes. */
	private static final int PASSES = 4;

	/** Rows in a band, and nodes along a row that are worked on together. */
	private static final int BAND_ROWS = 32;
	private static final int STRETCH = 64;

	private GridSweep() {
	}

	/** May change the node, but not the neighbour. */
	@FunctionalInterface
	interface Relaxation {
		void relax(int node, int neighbour, double blocks);
	}

	/**
	 * Visits every node with each of its neighbours, forward and back in turn.
	 *
	 * <p>A node must see what the pass has already made of the row before it, and of the nodes
	 * before it in its own row, but nothing newer. Pieces of the grid that lie far enough apart
	 * along a slant meet that at the same time, so they are worked on side by side. The result is
	 * that of going row by row.
	 */
	static void run(final int size, final double cell, final Relaxation relaxation) {
		double[] blocks = new double[Neighbours.COUNT];

		for (int k = 0; k < blocks.length; k++) {
			blocks[k] = cell * Neighbours.LENGTH[k];
		}

		int bands = (size + BAND_ROWS - 1) / BAND_ROWS;

		// Each row of a band starts one node earlier than the row before it.
		int stretches = (size + BAND_ROWS - 1 + STRETCH - 1) / STRETCH;

		for (int pass = 0; pass < PASSES; pass++) {
			boolean back = pass % 2 == 1;

			// A band is two stretches behind the one before it.
			for (int turn = 0; turn < stretches + 2 * (bands - 1); turn++) {
				int now = turn;
				int first = Math.max(0, (now - stretches + 2) / 2);
				int end = Math.min(bands, now / 2 + 1);
				IntStream.range(first, end).parallel().forEach(band ->
						visit(size, band, now - 2 * band, back, blocks, relaxation));
			}
		}
	}

	/** One stretch of a band. Going back, both are counted from the far corner. */
	private static void visit(
			final int size, final int band, final int stretch, final boolean back,
			final double[] blocks, final Relaxation relaxation) {
		int lastNode = size * size - 1;

		for (int row = 0; row < BAND_ROWS && band * BAND_ROWS + row < size; row++) {
			int start = (band * BAND_ROWS + row) * size;
			int from = Math.max(0, stretch * STRETCH - row);
			int to = Math.min(size, (stretch + 1) * STRETCH - row);

			for (int q = start + from; q < start + to; q++) {
				relax(size, back ? lastNode - q : q, blocks, relaxation);
			}
		}
	}

	private static void relax(
			final int size, final int c, final double[] blocks, final Relaxation relaxation) {
		int i = c % size;
		int j = c / size;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			int a = i + Neighbours.DX[k];
			int b = j + Neighbours.DZ[k];

			if (a >= 0 && b >= 0 && a < size && b < size) {
				relaxation.relax(c, b * size + a, blocks[k]);
			}
		}
	}
}
