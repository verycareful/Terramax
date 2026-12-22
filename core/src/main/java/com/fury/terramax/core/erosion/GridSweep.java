package com.fury.terramax.core.erosion;

/** Carries values from node to node across a whole square grid. */
final class GridSweep {
	/** Two passes each way carry a distance around the bends a river makes. */
	private static final int PASSES = 4;

	private GridSweep() {
	}

	@FunctionalInterface
	interface Relaxation {
		void relax(int node, int neighbour, double blocks);
	}

	/** Visits every node with each of its neighbours, forward and back in turn. */
	static void run(final int size, final double cell, final Relaxation relaxation) {
		int nodes = size * size;

		for (int pass = 0; pass < PASSES; pass++) {
			for (int q = 0; q < nodes; q++) {
				int c = pass % 2 == 0 ? q : nodes - 1 - q;
				int i = c % size;
				int j = c / size;

				for (int k = 0; k < Neighbours.COUNT; k++) {
					int a = i + Neighbours.DX[k];
					int b = j + Neighbours.DZ[k];

					if (a >= 0 && b >= 0 && a < size && b < size) {
						relaxation.relax(c, b * size + a, cell * Neighbours.LENGTH[k]);
					}
				}
			}
		}
	}
}
