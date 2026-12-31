// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.PackedValues;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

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
		Part part = Part.of(grid, centreX, centreZ, half);
		float[] heights = new float[part.size * part.size];

		for (int c = 0; c < heights.length; c++) {
			heights[c] = (float) grid.heights[part.node(grid, c)];
		}

		return new KeptHeights(seed, grid.cell, part.size,
				grid.firstX + part.fromI, grid.firstZ + part.fromJ, heights);
	}

	void writeTo(final DataOutputStream out) throws IOException {
		writePlace(out);
		PackedValues.writeFloats(out, heights, size);
	}

	static KeptHeights readFrom(final DataInputStream in, final long seed) throws IOException {
		double cell = in.readDouble();
		int size = in.readInt();

		return new KeptHeights(seed, cell, size, in.readLong(), in.readLong(),
				PackedValues.readFloats(in, size));
	}

	/** The square of a grid's nodes that a window keeps. */
	record Part(int fromI, int fromJ, int size) {
		static Part of(final ErosionGrid grid,
				final double centreX, final double centreZ, final double half) {
			return new Part(
					(int) (Math.floor((centreX - half) / grid.cell) - grid.firstX) - BORDER,
					(int) (Math.floor((centreZ - half) / grid.cell) - grid.firstZ) - BORDER,
					(int) Math.ceil(2.0 * half / grid.cell) + 2 * BORDER + 2);
		}

		/** The grid's number for a kept node. */
		int node(final ErosionGrid grid, final int kept) {
			return (fromJ + kept / size) * grid.size + fromI + kept % size;
		}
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
