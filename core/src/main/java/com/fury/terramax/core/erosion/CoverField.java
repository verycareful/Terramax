// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.util.FractalNoise2D;

/**
 * Tells what lies on the rock from what brought it there.
 *
 * <p>Waves sort the shore: they throw sand onto open coasts, leave only gravel on steep ones,
 * and let mud settle where they do not reach. Wind sweeps exposed desert down to gravel and
 * drops the sand in hollows and behind hills. Elsewhere rain and warmth decide whether grass
 * closes over the soil. Where nothing loose stays, the rock is bare. {@link SnowField} lays snow
 * and ice over all of it.
 *
 * <p>Noise only moves the edges between covers, so that none runs along a contour. It works in
 * clumps: a random value for each block would speckle wide bands of level ground.
 */
public final class CoverField {
	private static final long SALT_PATCH = 0x428A2F98L;
	private static final long SALT_WIDE = 0x71374491L;
	private static final long SALT_DRIFT = 0xB5C0FBCFL;
	private static final long SALT_RAGGED = 0xE9B5DBA5L;
	private static final long SALT_CLUMP = 0x3956C25BL;

	/** Width in blocks of the clumps that edges between covers break up in, and their say. */
	private static final double RAGGED_WIDTH = 9.0;
	private static final double RAGGED_SAY = 0.2;

	/** Loose ground thinner than this leaves the top block rock. */
	private static final double LEAST_DEPTH = 0.5;

	/** Share of fallen rubble from which the ground looks like rubble. */
	private static final double MOSTLY_RUBBLE = 0.5;

	/** Slopes under water too steep for anything but gravel, and for anything at all. */
	private static final double GRAVEL_BED_SLOPE = 0.45;
	private static final double BARE_BED_SLOPE = 0.9;
	private static final double SEDIMENT_DEPTH = 3.0;

	/** Depth to which waves stir the bed, in still water and added on the open sea. */
	private static final double STILL_WAVE_DEPTH = 3.0;
	private static final double OPEN_WAVE_DEPTH = 32.0;

	/** How far the edge of the stirred bed wanders over long and short distances. */
	private static final double STIR_WANDER = 0.25;
	private static final double STIR_PATCH = 0.2;

	/** Share of the clumps' say on the sea bed, so level that at full strength they cover it in spots. */
	private static final double STIR_RAGGED = 0.15;

	/** Depth past which only the finest clay arrives, and how far that wanders. */
	private static final double CLAY_DEPTH = 60.0;
	private static final double CLAY_RANGE = 20.0;

	/** Openness under which water is sheltered: mud settles, and grass reaches the edge. */
	private static final double SHELTERED = 0.12;

	/** Openness of a lake, whatever its size. */
	private static final double LAKE_WAVES = 0.05;

	/** Rain from which streams bring mud. */
	private static final double MUDDY_RAIN = 0.004;

	/** Height waves throw sand to, in still water and added on the open sea. */
	private static final double STILL_RUNUP = 0.3;
	private static final double OPEN_RUNUP = 3.4;

	/** Blocks inland that a beach reaches, in still water and added on the open sea. */
	private static final double STILL_BEACH = 10.0;
	private static final double OPEN_BEACH = 80.0;

	/** Slopes a beach of sand and one of gravel end at. */
	private static final double SAND_BEACH_SLOPE = 0.3;
	private static final double GRAVEL_BEACH_SLOPE = 0.8;
	private static final double BEACH_DEPTH = 3.0;

	/** Blocks inland and above the sea that the low ground around sheltered water reaches. */
	private static final double BAY_SHORE = 70.0;
	private static final double BAY_HEIGHT = 2.5;

	/** Blocks inland that a rocky coast reaches, and its least height over the sea and rise per block. */
	private static final double ROCKY_SHORE = 40.0;
	private static final double ROCKY_HEIGHT = 5.0;
	private static final double ROCKY_RISE = 0.5;

	/** Fall of a river per block that keeps its whole bed gravel, and what else weighs in. */
	private static final double GRAVEL_FALL = 0.03;
	private static final double INSIDE_SAY = 0.7;
	private static final double RIVER_PATCH_SAY = 0.4;
	private static final double MOSTLY_GRAVEL = 0.5;

	/** Bars of gravel that a river leaves beside its water: their width, and how high they lie. */
	private static final double BAR_WIDTH = 5.0;
	private static final double BAR_HEIGHT = 1.6;
	private static final double BAR_DEPTH = 2.0;

	/** Slope up to which a river lays down more than it takes. */
	private static final double LEVEL_BED_SLOPE = 0.4;

	/**
	 * Blocks past a bed's edge where its bare nodes still thin the loose ground, and what lies
	 * there instead: a level river leaves its load. The same goes for ground that is itself
	 * sediment.
	 */
	private static final double BED_EDGE = 8.0;
	private static final LooseGround RIVER_LOAD = new LooseGround(2.0, 0.0);

	/** Rain at which no ground is desert, and the warmth over which dry ground becomes it. */
	private static final double DESERT_RAIN = 0.0015;
	private static final double DESERT_FROM = 10.0;
	private static final double DESERT_RANGE = 7.0;

	private static final double DESERT_PATCH = 0.4;
	private static final double MOSTLY_DESERT = 0.5;

	/** How exposed desert may be and still keep its sand, and what weighs in. */
	private static final double SWEPT = 0.2;
	private static final double RISE_SAY = 0.55;
	private static final double LEE_SAY = 1.6;
	private static final double DRIFT_SAY = 0.6;

	/** Blocks between the places along the wind that a drift is averaged over, and their number. */
	private static final double DRIFT_STEP = 25.0;
	private static final int DRIFT_STEPS = 5;

	/** The same for the clumps that sand, gravel and snow mix in, their width, and what they weigh. */
	private static final double CLUMP_STEP = 3.0;
	private static final int CLUMP_STEPS = 2;
	private static final double CLUMP_WIDTH = 9.0;
	private static final double CLUMP_SAY = 0.2;

	/** Blocks of sandstone under desert sand. */
	private static final double SANDSTONE_DEPTH = 4.0;

	/** Rain at which grass closes, on cold ground and added on hot, which dries faster. */
	private static final double COLD_GRASS_RAIN = 0.003;
	private static final double HOT_GRASS_RAIN = 0.004;
	private static final double HOT = 25.0;

	/** Grass that cool ground keeps without any rain, from dew and snow. */
	private static final double COOL_GRASS = 0.35;
	private static final double COOL_RANGE = 14.0;

	/** Temperature from which grass grows, and the rise to where cold does not hold it back. */
	private static final double GRASS_FROM = -4.0;
	private static final double GRASS_RANGE = 6.0;

	/** Share of closed grass at which the ground looks green. */
	private static final double GREEN = 0.32;
	private static final double PATCH_SAY = 0.8;
	private static final double DRY_CREST = 0.15;

	private final RockField rocks;
	private final TemperatureField temperature;
	private final FractalNoise2D patch;
	private final FractalNoise2D wide;
	private final FractalNoise2D ragged;
	private final WindStreaks drift;
	private final WindStreaks clump;
	private final SnowField snow;

	CoverField(
			final long seed, final RockField rocks, final TemperatureField temperature,
			final PrevailingWind wind) {
		this.rocks = rocks;
		this.temperature = temperature;
		this.patch = FractalNoise2D.standard(seed ^ SALT_PATCH, 4, 70.0);
		this.wide = FractalNoise2D.standard(seed ^ SALT_WIDE, 3, 420.0);
		this.ragged = FractalNoise2D.standard(seed ^ SALT_RAGGED, 2, RAGGED_WIDTH);
		this.drift = new WindStreaks(FractalNoise2D.standard(seed ^ SALT_DRIFT, 2, 80.0),
				wind, DRIFT_STEP, DRIFT_STEPS);
		this.clump = new WindStreaks(FractalNoise2D.standard(seed ^ SALT_CLUMP, 2, CLUMP_WIDTH),
				wind, CLUMP_STEP, CLUMP_STEPS);
		this.snow = new SnowField(temperature, wide, clump);
	}

	/**
	 * The cover of one column.
	 *
	 * @param ground     the finished ground
	 * @param surface    its height here
	 * @param waterLevel level of the water over it, or lower than any ground where it is dry
	 * @param river      the river the column lies in or beside
	 */
	public GroundCover at(
			final double x, final double z, final ErodedGround ground,
			final double surface, final double waterLevel, final RiverSample river) {
		Site site = siteAt(x, z, ground, surface, waterLevel);

		if (TerrainColumn.holdsWater(surface, waterLevel)) {
			return (river.onWater() ? riverBed(site, river) : underWater(site))
					.under(snow.onWater(site, river.onWater()));
		}

		return onDryGround(site, river, ground).under(snow.onLand(site));
	}

	/** The kind of seashore a place on dry land belongs to. */
	public Shore shoreAt(
			final double x, final double z, final ErodedGround ground, final double surface) {
		Site site = siteAt(x, z, ground, surface, TerrainColumn.NO_WATER);
		double inland = site.exposure().inland();
		double uneven = 1.0 + site.patch();
		boolean sheltered = site.exposure().waves() < SHELTERED;

		if (beach(site) != Cover.NONE) {
			return sheltered ? Shore.SHELTERED_BEACH : Shore.BEACH;
		}

		if (sheltered && inland < BAY_SHORE * uneven && surface < BAY_HEIGHT * uneven) {
			return Shore.SHELTERED;
		}

		return inland < ROCKY_SHORE * uneven && surface > ROCKY_HEIGHT + ROCKY_RISE * inland
				? Shore.ROCKY : Shore.NONE;
	}

	private Site siteAt(
			final double x, final double z, final ErodedGround ground,
			final double surface, final double waterLevel) {
		GroundStyle style = rocks.styleAt(x, z);

		return new Site(x, z, ground, surface, waterLevel - surface,
				waterLevel != WindowSolver.SHORE, ground.exposureAt(x, z), style.rain(),
				style.seaTemperature() - temperature.cooling(surface), patch.sample(x, z),
				RAGGED_SAY * ragged.sample(x, z));
	}

	/** Whether fresh snow stays at this height. Needs no solved ground. */
	public boolean snowSettlesAt(final double x, final double z, final double height) {
		return rocks.climateAt(x, z).seaTemperature() - temperature.cooling(height)
				< TemperatureField.SNOWLINE_CELSIUS;
	}

	private GroundCover onDryGround(
			final Site site, final RiverSample river, final ErodedGround ground) {
		if (isBar(site, river)) {
			return GroundCover.of(Cover.GRAVEL, BAR_DEPTH);
		}

		Cover beach = beach(site);

		if (beach != Cover.NONE) {
			return GroundCover.of(beach, BEACH_DEPTH);
		}

		LooseGround loose = ground.looseAt(site.x(), site.z());

		boolean laidDown = loose.depth() < RIVER_LOAD.depth()
				&& (river.edge() < BED_EDGE || ground.isHeldUp(site.x(), site.z(), site.surface()))
				&& site.slope() < LEVEL_BED_SLOPE;

		return onLand(site, laidDown ? RIVER_LOAD : loose);
	}

	/** What a river's bed is made of: gravel where the water is fast or a bend slows it, else sand or mud. */
	private static GroundCover riverBed(final Site site, final RiverSample river) {
		if (site.slope() > BARE_BED_SLOPE) {
			return GroundCover.BARE;
		}

		return GroundCover.of(isGravel(site, river) ? Cover.GRAVEL
				: site.rain() > MUDDY_RAIN ? Cover.MUD : Cover.SAND, SEDIMENT_DEPTH);
	}

	private static boolean isGravel(final Site site, final RiverSample river) {
		return Math.min(1.0, river.fall() / GRAVEL_FALL) + INSIDE_SAY * river.inside()
				+ RIVER_PATCH_SAY * site.patch() + site.ragged() > MOSTLY_GRAVEL;
	}

	/** Whether the river has left gravel beside its water. */
	private static boolean isBar(final Site site, final RiverSample river) {
		return river.edge() < BAR_WIDTH * (1.0 + site.patch() + site.ragged())
				&& Math.abs(site.surface() - river.level()) < BAR_HEIGHT && isGravel(site, river);
	}

	private GroundCover underWater(final Site site) {
		double slope = site.slope();

		if (slope > BARE_BED_SLOPE) {
			return GroundCover.BARE;
		}

		if (slope > GRAVEL_BED_SLOPE) {
			return GroundCover.of(Cover.GRAVEL, SEDIMENT_DEPTH);
		}

		double waves = site.lake() ? LAKE_WAVES : reaching(site.exposure());
		double wander = wide.sample(site.x(), site.z());
		double stirred = site.depth() / (STILL_WAVE_DEPTH + OPEN_WAVE_DEPTH * waves)
				+ STIR_WANDER * wander + STIR_PATCH * site.patch()
				+ STIR_RAGGED * site.ragged();

		if (stirred < 1.0) {
			return GroundCover.of(waves < SHELTERED && site.rain() > MUDDY_RAIN
					? Cover.MUD : Cover.SAND, SEDIMENT_DEPTH);
		}

		return GroundCover.of(site.depth() > CLAY_DEPTH + CLAY_RANGE * wander
				? Cover.CLAY : Cover.MUD, SEDIMENT_DEPTH);
	}

	/** Waves lose their strength on the way up an inlet. */
	private static double reaching(final Exposure exposure) {
		return exposure.waves() * Math.exp(-exposure.inland() / (STILL_BEACH + OPEN_BEACH));
	}

	/** The kind of beach here, or none. */
	private static Cover beach(final Site site) {
		double waves = site.exposure().waves();
		double uneven = 1.0 + site.patch();

		if (waves < SHELTERED && site.rain() > MUDDY_RAIN
				|| site.surface() > (STILL_RUNUP + OPEN_RUNUP * waves) * uneven
				|| site.exposure().inland() > (STILL_BEACH + OPEN_BEACH * waves) * uneven) {
			return Cover.NONE;
		}

		double slope = site.slope();

		if (slope > GRAVEL_BEACH_SLOPE) {
			return Cover.NONE;
		}

		return slope > SAND_BEACH_SLOPE * (1.0 + site.patch()) ? Cover.GRAVEL : Cover.SAND;
	}

	private GroundCover onLand(final Site site, final LooseGround loose) {
		if (loose.depth() < LEAST_DEPTH) {
			return GroundCover.BARE;
		}

		if (loose.rubble() > MOSTLY_RUBBLE) {
			return GroundCover.of(Cover.GRAVEL, loose.depth());
		}

		double desert = (1.0 - smoothstep(site.rain() / DESERT_RAIN))
				* smoothstep((site.warmth() - DESERT_FROM) / DESERT_RANGE);

		if (desert + DESERT_PATCH * site.patch() + site.ragged() > MOSTLY_DESERT) {
			return desert(site, loose);
		}

		return GroundCover.of(green(site) > GREEN ? Cover.GRASS : Cover.BARE_SOIL, loose.depth());
	}

	private GroundCover desert(final Site site, final LooseGround loose) {
		double swept = RISE_SAY * site.exposure().rise() - LEE_SAY * site.exposure().lee()
				+ DRIFT_SAY * drift.sample(site.x(), site.z())
				+ CLUMP_SAY * clump.sample(site.x(), site.z());

		return swept < SWEPT ? new GroundCover(Cover.SAND, loose.depth(), SANDSTONE_DEPTH, Frost.NONE)
				: GroundCover.of(Cover.DESERT_GRAVEL, loose.depth());
	}

	/** How far grass closes over the soil, 0 to 1, moved by patches and drier on crests. */
	private static double green(final Site site) {
		double warmth = site.warmth();
		double watered = smoothstep(site.rain()
				/ (COLD_GRASS_RAIN + HOT_GRASS_RAIN * smoothstep(warmth / HOT)));
		double kept = Math.max(watered, COOL_GRASS * (1.0 - smoothstep(warmth / COOL_RANGE)));

		return kept * smoothstep((warmth - GRASS_FROM) / GRASS_RANGE)
				+ PATCH_SAY * site.patch() - DRY_CREST * site.exposure().rise() + site.ragged();
	}
}
