package com.fury.terramax.core.erosion;

import com.fury.terramax.core.util.FractalNoise2D;

/**
 * The irregularity of the ground, all of it from the world seed.
 *
 * @param rock  hard and soft patches
 * @param rough uneven uplift, and where hard layers and bands lie
 * @param grain small-scale variation of the hillside slope
 * @param age   how long a range has been wearing down
 */
record ErosionNoise(
		FractalNoise2D rock, FractalNoise2D rough, FractalNoise2D grain, FractalNoise2D age) {
	private static final long SALT_ROCK = 0x5DEECE66DL;
	private static final long SALT_ROUGH = 0x2545F491L;
	private static final long SALT_GRAIN = 0x9E3779B9L;
	private static final long SALT_AGE = 0x6A09E667L;

	/** Slower fall-off than usual, so the smallest gullies differ too. */
	private static final double GRAIN_PERSISTENCE = 0.75;

	private static final double AGE_WAVELENGTH = 16_000.0;

	static ErosionNoise create(final long seed, final ErosionSettings.Rock rock) {
		return new ErosionNoise(
				FractalNoise2D.standard(seed ^ SALT_ROCK, 3, rock.wavelength()),
				FractalNoise2D.standard(seed ^ SALT_ROUGH, 4, rock.roughWavelength()),
				new FractalNoise2D(seed ^ SALT_GRAIN, 5, rock.grainWavelength(),
						2.0, GRAIN_PERSISTENCE),
				FractalNoise2D.standard(seed ^ SALT_AGE, 2, AGE_WAVELENGTH));
	}
}
