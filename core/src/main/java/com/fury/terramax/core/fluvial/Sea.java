// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/**
 * Which ground of a lattice is sea.
 *
 * <p>Ground under the sea's level is sea where enough of it lies together. A smaller patch
 * inland is the floor of a basin, and what stands there is up to the climate.
 */
final class Sea {
	/** Square blocks of low ground that make a sea. */
	private static final double LEAST_AREA = 2.5e9;

	private final boolean[] sea;

	/** The sides of the lattice past which low ground of unknown size runs on, and 0 where the size is known. */
	private final byte[] unsure;

	Sea(final FlowLattice flow) {
		int size = flow.size();
		this.sea = new boolean[size];
		this.unsure = new byte[size];
		int least = (int) Math.ceil(LEAST_AREA / (flow.spacing() * flow.spacing()));
		boolean[] known = new boolean[size];
		int[] patch = new int[size];

		for (int start = 0; start < size; start++) {
			if (known[start] || flow.surface(start) >= 0.0) {
				continue;
			}

			int count = 0;
			int cut = Sides.NONE;
			patch[count++] = start;
			known[start] = true;

			for (int next = 0; next < count; next++) {
				int x = flow.cellX(patch[next]);
				int z = flow.cellZ(patch[next]);
				cut |= Sides.within(flow, patch[next], 1);

				for (int nz = Math.max(0, z - 1); nz <= Math.min(flow.depth() - 1, z + 1); nz++) {
					for (int nx = Math.max(0, x - 1); nx <= Math.min(flow.width() - 1, x + 1); nx++) {
						int j = flow.index(nx, nz);

						if (!known[j] && flow.surface(j) < 0.0) {
							known[j] = true;
							patch[count++] = j;
						}
					}
				}
			}

			boolean large = count >= least;

			for (int k = 0; k < count && (large || cut != Sides.NONE); k++) {
				sea[patch[k]] = true;
				unsure[patch[k]] = (byte) (large ? Sides.NONE : cut);
			}
		}
	}

	boolean holds(final int i) {
		return sea[i];
	}

	/** The {@link Sides} past which a wider lattice might show that a cell is no sea after all. */
	int unsureSides(final int i) {
		return unsure[i];
	}
}
