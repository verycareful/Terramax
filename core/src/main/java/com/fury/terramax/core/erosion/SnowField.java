// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.util.FractalNoise2D;

/**
 * Tells where snow lasts and water stays frozen.
 *
 * <p>Snow lasts where less melts than falls, so heavy snowfall and shelter from the wind carry
 * it into warmer ground. It slides off slopes too steep for it. Moist snow near freezing clings
 * to steeper ground than cold dry snow, and gullies catch what slides off the faces beside
 * them. The steepest gullies turn it to ice, and the faces stay bare.
 *
 * <p>Its edges break up in clumps drawn out along the wind. Mixing single blocks instead would
 * speckle gentle ground, where a hundred blocks can lie within half a degree.
 *
 * <p>Level ground under the snow line keeps a thin cover however little snow falls, as next to none
 * of it melts.
 */
final class SnowField {
	/** Warmth no snow or ice lasts in, whatever else helps it. */
	private static final double ALWAYS_THAWS = 3.0;

	/** Warmth at which snow lasts without any snowfall, and what weighs in, in degrees. */
	private static final double DRY_LINE = TemperatureField.SNOWLINE_CELSIUS - 1.5;
	private static final double SNOWFALL_SAY = 3.0;
	private static final double LEE_SAY = 1.5;
	private static final double WIDE_SAY = 1.5;
	private static final double PATCH_SAY = 1.2;
	private static final double CLUMP_SAY = 0.9;

	/**
	 * The thin cover of level ground: degrees past the snow line it counts as at most, half the
	 * degrees its ragged edge reaches into warmer ground, and the slopes over which it thins out.
	 */
	private static final double THIN_COVER = 0.6;
	private static final double THIN_EDGE = 0.4;
	private static final double LEVEL_SLOPE = 0.5;
	private static final double LEVEL_RANGE = 0.5;

	/** Rain from which more snowfall makes no difference. */
	private static final double HEAVY_SNOWFALL = 0.03;

	/** Slope that cold dry snow holds on, and what weighs in. */
	private static final double DRY_HOLD = 1.7;
	private static final double MOIST_HOLD = 0.8;
	private static final double LEE_HOLD = 0.3;
	private static final double PATCH_HOLD = 0.5;
	private static final double CLUMP_HOLD = 0.25;

	/** Degrees under freezing at which snow is dry. */
	private static final double DRY_SNOW = 14.0;

	/** Share of that slope at the snow line, and its rise for each degree colder. */
	private static final double HOLD_AT_LINE = 0.6;
	private static final double HOLD_PER_DEGREE = 0.2;

	/** Slope a gully adds for each block it is cut in, and the most it adds. */
	private static final double GULLY_HOLD = 0.25;
	private static final double MOST_GULLY_HOLD = 0.8;

	/** Blocks of snow for each degree under the snow line, and the most, across the slope. */
	private static final double DEPTH_PER_DEGREE = 0.8;
	private static final double DEEPEST = 2.0;

	/** Ice needs a gully this deep, this many degrees under the line and this much snowfall. */
	private static final double ICE_HOLLOW = 0.7;
	private static final double ICE_COLD = 2.0;
	private static final double ICE_SNOWFALL = 0.3;
	private static final double ICE_DEPTH = 1.2;

	/** Where drifts stay loose: how cold, how level, and how hollow and sheltered. */
	private static final double POWDER_COLD = 2.0;
	private static final double POWDER_SLOPE = 0.8;
	private static final double POWDER_DRIFT = 1.4;
	private static final double RISE_SAY = 0.5;
	private static final double DRIFT_PATCH = 1.6;
	private static final double POWDER_DEPTH = 3.0;

	/** Warmth at which lakes and small streams, sheltered sea and large rivers freeze, and the open sea after. */
	private static final double LAKE_FREEZES = -2.0;
	private static final double SEA_FREEZES = -4.0;
	private static final double RIVER_FREEZES = -6.0;
	private static final double WAVES_SAY = 3.0;

	/** Width up to which a stream freezes as a lake does, and from which it is a large river. */
	private static final double STREAM_WIDTH = 12.0;
	private static final double LARGE_WIDTH = 40.0;

	private final TemperatureField temperature;
	private final FractalNoise2D wide;
	private final WindStreaks clump;

	/**
	 * @param wide  noise that moves the edges over hundreds of blocks
	 * @param clump noise that breaks them up over a few
	 */
	SnowField(final TemperatureField temperature, final FractalNoise2D wide, final WindStreaks clump) {
		this.temperature = temperature;
		this.wide = wide;
		this.clump = clump;
	}

	/** The snow or ice on dry ground. */
	Frost onLand(final Site site) {
		if (site.warmth() > ALWAYS_THAWS) {
			return Frost.NONE;
		}

		double clumped = clump.sample(site.x(), site.z());
		double snowfall = smoothstep(site.rain() / HEAVY_SNOWFALL);
		double lee = site.exposure().lee();
		double colder = DRY_LINE + SNOWFALL_SAY * snowfall + LEE_SAY * lee
				+ WIDE_SAY * wide.sample(site.x(), site.z()) + PATCH_SAY * site.patch()
				+ CLUMP_SAY * clumped - site.warmth();
		double thin = Math.min(THIN_COVER, TemperatureField.SNOWLINE_CELSIUS - site.warmth()
				+ THIN_EDGE * (1.0 + clumped));

		if (Math.max(colder, thin) <= 0.0) {
			return Frost.NONE;
		}

		double slope = site.slope();
		colder = Math.max(colder, thin * (1.0 - smoothstep((slope - LEVEL_SLOPE) / LEVEL_RANGE)));

		if (colder <= 0.0) {
			return Frost.NONE;
		}

		double hold = (DRY_HOLD
				+ MOIST_HOLD * snowfall * smoothstep(1.0 + site.warmth() / DRY_SNOW)
				+ LEE_HOLD * lee + PATCH_HOLD * site.patch() + CLUMP_HOLD * clumped)
				* Math.min(1.0, HOLD_AT_LINE + HOLD_PER_DEGREE * colder);
		double steepness = Math.hypot(1.0, slope);

		if (slope > hold) {
			double hollow = site.hollow();

			if (slope > hold + Math.min(MOST_GULLY_HOLD, GULLY_HOLD * hollow)) {
				return hollow > ICE_HOLLOW && colder > ICE_COLD && snowfall > ICE_SNOWFALL
						? new Frost(Frost.Kind.GULLY_ICE, ICE_DEPTH * steepness) : Frost.NONE;
			}
		}

		double drift = lee - RISE_SAY * site.exposure().rise() + DRIFT_PATCH * site.patch();

		if (colder > POWDER_COLD && slope < POWDER_SLOPE && drift > POWDER_DRIFT) {
			return new Frost(Frost.Kind.POWDER_SNOW, POWDER_DEPTH);
		}

		return new Frost(Frost.Kind.SNOW,
				steepness * Math.min(DEEPEST, DEPTH_PER_DEGREE * colder));
	}

	/**
	 * The ice on standing water.
	 *
	 * @param river the river the water may belong to. The stronger its current, the longer it stays open
	 */
	Frost onWater(final Site site, final RiverSample river) {
		double warmth = site.warmth() + temperature.cooling(site.surface())
				- temperature.cooling(site.surface() + site.depth());

		if (warmth > ALWAYS_THAWS) {
			return Frost.NONE;
		}

		double freezes = river.onWater()
				? lerp(LAKE_FREEZES, RIVER_FREEZES,
						smoothstep((river.width() - STREAM_WIDTH) / (LARGE_WIDTH - STREAM_WIDTH)))
				: site.lake() ? LAKE_FREEZES : SEA_FREEZES - WAVES_SAY * site.exposure().waves();
		double uneven = WIDE_SAY * wide.sample(site.x(), site.z()) + PATCH_SAY * site.patch()
				+ CLUMP_SAY * clump.sample(site.x(), site.z());

		return warmth < freezes + uneven ? Frost.ON_WATER : Frost.NONE;
	}
}
