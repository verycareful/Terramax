// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.stream.IntStream;

/** A grid being solved, with every node's place held in memory. */
final class ErosionGrid extends JitteredNodes {
	final double[] x;
	final double[] z;
	final double[] heights;

	ErosionGrid(
			final long seed, final double cell,
			final double centreX, final double centreZ, final double half) {
		this(seed, cell, (int) (2.0 * half / cell) + 1,
				Math.round((centreX - half) / cell), Math.round((centreZ - half) / cell));
	}

	ErosionGrid(
			final long seed, final double cell, final int size, final long firstX, final long firstZ) {
		super(seed, cell, size, firstX, firstZ);

		int nodes = size * size;
		this.x = new double[nodes];
		this.z = new double[nodes];
		this.heights = new double[nodes];

		IntStream.range(0, nodes).parallel().forEach(c -> {
			x[c] = placeX(c % size, c / size);
			z[c] = placeZ(c % size, c / size);
		});
	}

	int nodes() {
		return heights.length;
	}

	double distance(final int a, final int b) {
		return Math.hypot(x[a] - x[b], z[a] - z[b]);
	}

	@Override
	double nodeX(final int i, final int j) {
		return x[j * size + i];
	}

	@Override
	double nodeZ(final int i, final int j) {
		return z[j * size + i];
	}

	@Override
	double height(final int i, final int j) {
		return heights[j * size + i];
	}
}
