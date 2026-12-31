// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/** The eight nodes around a grid node: the four sides, then the four corners. */
final class Neighbours {
	static final int COUNT = 8;
	static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1};
	static final int[] DZ = {0, 0, 1, -1, 1, -1, 1, -1};

	/** Distance to each, in cells. */
	static final double[] LENGTH = new double[COUNT];

	static {
		for (int k = 0; k < COUNT; k++) {
			LENGTH[k] = Math.hypot(DX[k], DZ[k]);
		}
	}

	private Neighbours() {
	}
}
