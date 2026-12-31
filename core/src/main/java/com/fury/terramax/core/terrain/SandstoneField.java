// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.geology.SandstoneKind;
import com.fury.terramax.core.util.FractalNoise2D;

/**
 * Which kind of sandstone lies at a place.
 *
 * <p>One bed runs from the lowland into the mountains, so its colour has to change along the way.
 * Noise breaks that edge up into clumps.
 */
final class SandstoneField {
	private static final long SALT = 0x5BE0CD19137E2179L;

	/** Size of the largest clumps, in blocks. */
	private static final double CLUMP_WAVELENGTH = 40.0;
	private static final int CLUMP_OCTAVES = 3;

	/** How far the noise moves the edge, as a share of the relief that makes a range. */
	private static final double UNEVEN = 0.6;

	private final FractalNoise2D clumps;

	SandstoneField(final long seed) {
		this.clumps = FractalNoise2D.standard(seed ^ SALT, CLUMP_OCTAVES, CLUMP_WAVELENGTH);
	}

	SandstoneKind at(final double worldX, final double worldZ, final TectonicHeight.Sample tectonic) {
		if (tectonic.type() == RangeType.CONTINENTAL_RIFT) {
			return SandstoneKind.RIFT;
		}

		double edge = Landform.RANGE_RELIEF * (1.0 + UNEVEN * clumps.sample(worldX, worldZ));

		return tectonic.relief() > edge ? SandstoneKind.MOUNTAIN : SandstoneKind.LOWLAND;
	}
}
