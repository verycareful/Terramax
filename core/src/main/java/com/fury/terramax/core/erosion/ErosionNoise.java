// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.FractalNoise2D;

/**
 * The irregularity of the ground, all of it from the world seed.
 *
 * @param rough uneven uplift
 * @param grain small-scale variation of the hillside slope
 * @param age   how long a range has been wearing down
 */
record ErosionNoise(
		FractalNoise2D rough, FractalNoise2D grain, FractalNoise2D age) {
	private static final long SALT_ROUGH = 0x2545F491L;
	private static final long SALT_GRAIN = 0x9E3779B9L;
	private static final long SALT_AGE = 0x6A09E667L;

	/** Slower fall-off than usual, so the smallest gullies differ too. */
	private static final double GRAIN_PERSISTENCE = 0.75;

	private static final double AGE_WAVELENGTH = 16_000.0;

	static ErosionNoise create(final long seed, final ErosionSettings.Texture texture) {
		return new ErosionNoise(
				FractalNoise2D.standard(seed ^ SALT_ROUGH, 4, texture.roughWavelength()),
				new FractalNoise2D(seed ^ SALT_GRAIN, 5, texture.grainWavelength(),
						2.0, GRAIN_PERSISTENCE),
				FractalNoise2D.standard(seed ^ SALT_AGE, 2, AGE_WAVELENGTH));
	}
}
