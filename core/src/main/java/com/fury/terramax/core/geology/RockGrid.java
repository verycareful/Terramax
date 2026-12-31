// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.geology;

/** The rocks under many places, held in a few bytes for each. */
public final class RockGrid {
	private static final Rock[] ROCKS = Rock.values();

	private final RockHistory history;
	private final float[] tops;
	private final float[] coreDepths;
	private final float[] graniteDepths;
	private final byte[] cores;

	public RockGrid(final RockHistory history, final int nodes) {
		this.history = history;
		this.tops = new float[nodes];
		this.coreDepths = new float[nodes];
		this.graniteDepths = new float[nodes];
		this.cores = new byte[nodes];
	}

	public void set(final int node, final RockColumn column) {
		tops[node] = column.top();
		coreDepths[node] = column.coreDepth();
		graniteDepths[node] = column.graniteDepth();
		cores[node] = (byte) column.core().ordinal();
	}

	public Rock at(final int node, final double height) {
		return history.rockAt(tops[node] - height, coreDepths[node], graniteDepths[node],
				ROCKS[cores[node]]);
	}
}
