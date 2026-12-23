package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.climate.Wind;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.FractalNoise2D;
import com.fury.terramax.core.util.Hashing;

/**
 * Tells what lies on the rock from what brought it there.
 *
 * <p>Waves sort the shore: they throw sand onto open coasts, leave only gravel on steep ones,
 * and let mud settle where they do not reach. Wind sweeps exposed desert down to gravel and
 * drops the sand in hollows and behind hills. Elsewhere rain and warmth decide whether grass
 * closes over the soil. Where nothing loose stays, the rock is bare.
 *
 * <p>Noise only moves the edges between covers, so that none runs along a contour.
 */
public final class CoverField {
	private static final long SALT_PATCH = 0x428A2F98L;
	private static final long SALT_WIDE = 0x71374491L;
	private static final long SALT_DRIFT = 0xB5C0FBCFL;
	private static final long SALT_GRAIN = 0xE9B5DBA5L;
	private static final long SALT_CLUMP = 0x3956C25BL;

	private static final double BLOCK_CENTRE = 0.5;

	/** Loose ground thinner than this leaves the top block rock. */
	private static final double LEAST_DEPTH = 0.5;

	/** Share of fallen rubble from which the ground looks like rubble. */
	private static final double MOSTLY_RUBBLE = 0.5;

	/** Width of the band in which single blocks of two covers mix. */
	private static final double GRAIN = 0.12;

	/** Blocks between the places a slope is measured over. */
	private static final double SLOPE_REACH = 3.0;

	/** Slopes under water too steep for anything but gravel, and for anything at all. */
	private static final double GRAVEL_BED_SLOPE = 0.45;
	private static final double BARE_BED_SLOPE = 0.9;
	private static final double SEDIMENT_DEPTH = 3.0;

	/** Depth to which waves stir the bed, in still water and added on the open sea. */
	private static final double STILL_WAVE_DEPTH = 3.0;
	private static final double OPEN_WAVE_DEPTH = 32.0;

	/** How far the edge of the stirred bed wanders over long and short distances. */
	private static final double STIR_WANDER = 0.25;
	private static final double STIR_PATCH = 0.12;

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

	/** Rise of the banks over a river's bed from which its gravel shows. */
	private static final double CUT_IN = 2.0;
	private static final double BANK_REACH = 14.0;
	private static final double BED_DEPTH = 2.0;

	/** Slope up to which a river lays down more than it takes. */
	private static final double LEVEL_BED_SLOPE = 0.4;

	/**
	 * Blocks past a bed's edge where its bare nodes still thin the loose ground, and what lies
	 * there instead: a level river leaves its load.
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

	/** The same for the clumps that sand and gravel mix in, their width, and what they weigh. */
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

	private final long seed;
	private final RockField rocks;
	private final TemperatureField temperature;
	private final PrevailingWind wind;
	private final ErosionSettings.Rivers rivers;
	private final FractalNoise2D patch;
	private final FractalNoise2D wide;
	private final FractalNoise2D drift;
	private final FractalNoise2D clump;

	CoverField(
			final long seed, final RockField rocks, final TemperatureField temperature,
			final PrevailingWind wind, final ErosionSettings.Rivers rivers) {
		this.seed = seed;
		this.rocks = rocks;
		this.temperature = temperature;
		this.wind = wind;
		this.rivers = rivers;
		this.patch = FractalNoise2D.standard(seed ^ SALT_PATCH, 4, 70.0);
		this.wide = FractalNoise2D.standard(seed ^ SALT_WIDE, 3, 420.0);
		this.drift = FractalNoise2D.standard(seed ^ SALT_DRIFT, 2, 80.0);
		this.clump = FractalNoise2D.standard(seed ^ SALT_CLUMP, 2, CLUMP_WIDTH);
	}

	/** Everything a column's cover follows from. The slope is worked out only when asked for. */
	private record Site(
			double x, double z, HeightField ground, double surface, double depth, boolean lake,
			Exposure exposure, double rain, double warmth, double patch, double grain) {
		double slope() {
			return Math.hypot(ground.heightAt(x + SLOPE_REACH, z) - surface,
					ground.heightAt(x, z + SLOPE_REACH) - surface) / SLOPE_REACH;
		}
	}

	/**
	 * The cover of one column.
	 *
	 * @param ground     the finished ground
	 * @param surface    its height here
	 * @param waterLevel level of the water over it, or lower than any ground where it is dry
	 * @param river      the nearest channel
	 */
	public GroundCover at(
			final double x, final double z, final ErodedGround ground,
			final double surface, final double waterLevel, final DrainageSample river) {
		GroundStyle style = rocks.styleAt(x, z);
		Site site = new Site(x, z, ground, surface, waterLevel - surface,
				waterLevel > WindowSolver.SHORE, ground.exposureAt(x, z), style.rain(),
				style.seaTemperature() - temperature.cooling(surface), patch.sample(x, z),
				(Hashing.unitDouble(seed ^ SALT_GRAIN, (long) Math.floor(x), (long) Math.floor(z), 0)
						- 0.5) * GRAIN);

		if (holdsWater(surface, waterLevel)) {
			return underWater(site);
		}

		boolean byRiver = isNear(river, BED_EDGE);

		if (byRiver && isCutIn(site, river)) {
			return GroundCover.of(Cover.GRAVEL, BED_DEPTH);
		}

		Cover beach = beach(site);

		if (beach != Cover.NONE) {
			return GroundCover.of(beach, BEACH_DEPTH);
		}

		LooseGround loose = ground.looseAt(x, z);

		return onLand(site, byRiver && loose.depth() < RIVER_LOAD.depth()
				&& site.slope() < LEVEL_BED_SLOPE ? RIVER_LOAD : loose);
	}

	/**
	 * Whether water fills a block here. Ground and water both fill the blocks whose middle they
	 * reach, so ground a little under the water's level still stands dry.
	 */
	private static boolean holdsWater(final double surface, final double waterLevel) {
		return Math.ceil(waterLevel - BLOCK_CENTRE) > Math.ceil(surface - BLOCK_CENTRE);
	}

	/** Whether a river large enough to hold the ground runs within some blocks of its bed's edge. */
	private boolean isNear(final DrainageSample river, final double blocks) {
		return river.hasChannel() && river.discharge() >= rivers.minDischarge()
				&& river.distance() < rivers.halfWidth() + blocks;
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
				+ STIR_WANDER * wander + STIR_PATCH * site.patch() + site.grain();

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

	/**
	 * Whether this is the bed of a river that shows.
	 *
	 * <p>Only one that has cut into the ground does. On level ground beds run straight from node
	 * to node, and a strip of gravel would draw the line.
	 */
	private boolean isCutIn(final Site site, final DrainageSample river) {
		if (river.distance() > rivers.halfWidth() * (1.0 + site.patch())) {
			return false;
		}

		double highest = Double.NEGATIVE_INFINITY;

		for (int k = 0; k < Neighbours.COUNT; k++) {
			double reach = BANK_REACH / Neighbours.LENGTH[k];
			highest = Math.max(highest, site.ground().heightAt(
					site.x() + Neighbours.DX[k] * reach, site.z() + Neighbours.DZ[k] * reach));
		}

		return highest - site.surface() > CUT_IN * (1.0 + site.patch() + site.grain());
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

		if (desert + DESERT_PATCH * site.patch() + site.grain() > MOSTLY_DESERT) {
			return desert(site, loose);
		}

		return GroundCover.of(green(site) > GREEN ? Cover.GRASS : Cover.BARE_SOIL, loose.depth());
	}

	private GroundCover desert(final Site site, final LooseGround loose) {
		double swept = RISE_SAY * site.exposure().rise() - LEE_SAY * site.exposure().lee()
				+ DRIFT_SAY * alongWind(drift, site.x(), site.z(), DRIFT_STEP, DRIFT_STEPS)
				+ CLUMP_SAY * alongWind(clump, site.x(), site.z(), CLUMP_STEP, CLUMP_STEPS);

		return swept < SWEPT ? new GroundCover(Cover.SAND, loose.depth(), SANDSTONE_DEPTH)
				: GroundCover.of(Cover.DESERT_GRAVEL, loose.depth());
	}

	/** Noise averaged along the wind, which draws it out into streaks that follow its turns. */
	private double alongWind(
			final FractalNoise2D noise, final double x, final double z,
			final double step, final int steps) {
		Wind blows = wind.directionAt(x, z);
		double sum = 0.0;

		for (int k = -steps; k <= steps; k++) {
			sum += noise.sample(x + k * step * blows.eastward(),
					z + k * step * blows.southward());
		}

		return sum / (2 * steps + 1);
	}

	/** How far grass closes over the soil, 0 to 1, moved by patches and drier on crests. */
	private static double green(final Site site) {
		double warmth = site.warmth();
		double watered = smoothstep(site.rain()
				/ (COLD_GRASS_RAIN + HOT_GRASS_RAIN * smoothstep(warmth / HOT)));
		double kept = Math.max(watered, COOL_GRASS * (1.0 - smoothstep(warmth / COOL_RANGE)));

		return kept * smoothstep((warmth - GRASS_FROM) / GRASS_RANGE)
				+ PATCH_SAY * site.patch() - DRY_CREST * site.exposure().rise() + site.grain();
	}
}
