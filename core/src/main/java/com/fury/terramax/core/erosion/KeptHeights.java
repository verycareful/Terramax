package com.fury.terramax.core.erosion;

/**
 * The usable middle of a solved grid.
 *
 * <p>Holds heights alone, in single precision: a node's place is hashed again when needed,
 * which is a third of the memory for a small cost per column.
 */
final class KeptHeights extends JitteredNodes {
	/** Nodes kept past the usable square on the low side: the fit reads one, a move adds none. */
	private static final int BORDER = 2;

	private final float[] heights;

	private KeptHeights(
			final long seed, final double cell, final int size,
			final long firstX, final long firstZ, final float[] heights) {
		super(seed, cell, size, firstX, firstZ);
		this.heights = heights;
	}

	static KeptHeights of(
			final ErosionGrid grid, final long seed,
			final double centreX, final double centreZ, final double half) {
		int fromI = (int) (Math.floor((centreX - half) / grid.cell) - grid.firstX) - BORDER;
		int fromJ = (int) (Math.floor((centreZ - half) / grid.cell) - grid.firstZ) - BORDER;
		int kept = (int) Math.ceil(2.0 * half / grid.cell) + 2 * BORDER + 2;
		float[] heights = new float[kept * kept];

		for (int j = 0; j < kept; j++) {
			for (int i = 0; i < kept; i++) {
				heights[j * kept + i] = (float) grid.height(fromI + i, fromJ + j);
			}
		}

		return new KeptHeights(
				seed, grid.cell, kept, grid.firstX + fromI, grid.firstZ + fromJ, heights);
	}

	@Override
	double nodeX(final int i, final int j) {
		return placeX(i, j);
	}

	@Override
	double nodeZ(final int i, final int j) {
		return placeZ(i, j);
	}

	@Override
	double height(final int i, final int j) {
		return heights[j * size + i];
	}
}
