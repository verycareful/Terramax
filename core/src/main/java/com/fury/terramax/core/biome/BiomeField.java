// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.biome;

import com.fury.terramax.core.climate.LocalClimate;
import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.RainBand;
import com.fury.terramax.core.climate.TemperatureBand;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.erosion.RockField;
import com.fury.terramax.core.erosion.Shore;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.region.RegionType;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.terrain.Landform;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.terrain.UpliftHeight;
import com.fury.terramax.core.util.Equaliser;
import com.fury.terramax.core.util.FractalNoise2D;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Chooses the biome of a column from what the ground there is, how warm it is and how much rain
 * falls.
 *
 * <p>Warmth is that which lays grass, sand and snow. Rain is averaged more widely than theirs, or
 * biomes would crowd where it changes fast, so grass can end a little beside a biome's edge. Each column takes after a place a little way off, in broad bends and in clumps,
 * so that no edge runs along a contour or a straight line. Moving the climate's values instead
 * would speckle wide bands of level ground, where climate changes over many kilometres.
 */
public final class BiomeField {
	private static final long SALT_WANDER = 0x6A09E667L;
	private static final long SALT_RAGGED = 0xBB67AE85L;
	private static final long SALT_MIX = 0xA54FF53AL;
	private static final long SALT_VARIANT = 0x3C6EF372L;

	/** Widths in blocks of the bends and of the clumps in an edge. */
	private static final double WANDER_WIDTH = 320.0;
	private static final double RAGGED_WIDTH = 28.0;

	/** Blocks away that the noise for the second axis is read. */
	private static final double OTHER_AXIS = 7_919.0;

	/** Blocks away that bends and clumps make a column take after. */
	private static final double WANDER_BLOCKS = 60.0;
	private static final double RAGGED_BLOCKS = 24.0;

	/** Blocks across the wide patches that neighbouring climates mix in, and what moves them. */
	private static final double MIX_WIDTH = 6_000.0;
	private static final double MIX_CELSIUS = 0.6;
	private static final double MIX_RAIN = 0.15;

	/** Blocks between patches of rare variants, and the share of the land they take. */
	private static final double VARIANT_SPACING = 2_600.0;
	private static final double VARIANT_SHARE = 0.2;

	/** The same share for the one variant that must stay a rare find. */
	private static final String RAREST = "mushroom_fields";
	private static final double RAREST_SHARE = 0.02;

	/** Blocks the variants' noise is measured over, to know its spread. */
	private static final double VARIANT_SPAN = 1_000_000.0;

	/** Depth from which the sea is open ocean. The shelf around land is shallower. */
	private static final double DEEP_SEA = 60.0;

	/**
	 * Rise per block from which ground is a steep face, which is where most of it is bare rock, and
	 * the blocks to each side it is measured over.
	 */
	private static final double STEEP_RISE = 1.5;
	private static final double STEEP_REACH = 12.0;

	/** How far a river's plain reaches past its bank: in blocks, in river widths, and at most. */
	private static final double PLAIN_LEAST = 12.0;
	private static final double PLAIN_WIDTHS = 1.0;
	private static final double PLAIN_MOST = 56.0;

	/** Blocks around a lake that its shore reaches. */
	private static final double LAKE_SHORE = 40.0;

	/** Height over the water up to which ground beside a river or lake is wet, and how far noise moves it. */
	private static final double WET_HEIGHT = 2.5;
	private static final double WET_RAGGED = 0.4;

	/** Rain from which level ground is a wetland, and the blocks it rises and falls at most. */
	private static final double WETLAND_RAIN = 0.015;
	private static final double WETLAND_RELIEF = 4.0;

	/** Share of what the air can hold from which a coast without rain has fog, and how high it reaches. */
	private static final double FOG_HUMIDITY = 0.7;
	private static final double FOG_HEIGHT = 120.0;

	/** Blocks inland that it reaches. */
	private static final double FOG_REACH = 700.0;

	/** Blocks from the middle of a small island to open water, and with no other land than islands. */
	private static final double SMALL_ISLAND = 500.0;
	private static final double FAR_FROM_LAND = 4_000.0;

	private static final int DIRECTIONS = 8;

	/** Blocks within which the uneroded shore lies wherever erosion leaves a beach. */
	private static final double BEACH_REACH = 64.0;

	/** Biomes that only belong where waves have laid a beach. */
	private static final Set<String> BEACHES = Set.of("beach", "snowy_beach");

	/** @param inland blocks to the sea */
	private record Seaside(Shore shore, double inland) {
		private static final Seaside UNKNOWN = new Seaside(Shore.NONE, Double.POSITIVE_INFINITY);
	}

	private final BiomeTable table = BiomeTable.standard();
	private final UpliftHeight uplift;
	private final DrainageMap drainage;
	private final RockField rocks;
	private final TemperatureField temperature;
	private final MoistureField air;
	private final WideRain rain;
	private final LevelGround level;
	private final FractalNoise2D wander;
	private final FractalNoise2D ragged;
	private final FractalNoise2D mix;
	private final FractalNoise2D variant;
	private final Equaliser variantSpread;

	public BiomeField(
			final long seed, final UpliftHeight uplift, final DrainageMap drainage,
			final RockField rocks, final TemperatureField temperature,
			final MoistureField air, final MoistureField rain) {
		this.uplift = uplift;
		this.drainage = drainage;
		this.rocks = rocks;
		this.temperature = temperature;
		this.air = air;
		this.rain = new WideRain(rain);
		this.level = new LevelGround(uplift);
		this.wander = FractalNoise2D.standard(seed ^ SALT_WANDER, 3, WANDER_WIDTH);
		this.ragged = FractalNoise2D.standard(seed ^ SALT_RAGGED, 2, RAGGED_WIDTH);
		this.mix = FractalNoise2D.standard(seed ^ SALT_MIX, 3, MIX_WIDTH);
		this.variant = FractalNoise2D.standard(seed ^ SALT_VARIANT, 3, VARIANT_SPACING);
		this.variantSpread = Equaliser.calibrate(variant, seed ^ SALT_VARIANT, VARIANT_SPAN);
	}

	/**
	 * @param column what the terrain gave for this place
	 * @param ground the same terrain
	 */
	public BiomeSpot at(
			final double x, final double z, final TerrainColumn column, final TerrainHeight ground) {
		return at(x, z, column, ground, column.isUnderWater() ? Seaside.UNKNOWN
				: new Seaside(ground.shoreAt(x, z, column.surface()), ground.inlandAt(x, z)));
	}

	/**
	 * The biome to expect before the ground is solved. Knows no seashores, which erosion moves.
	 *
	 * @param column what {@link TerrainHeight#unerodedColumnAt} gave for this place
	 */
	public BiomeSpot unerodedAt(final double x, final double z, final TerrainColumn column) {
		return expectedAt(x, z, column, uplift);
	}

	/**
	 * The biome to expect on ground of these heights. Knows no seashores.
	 *
	 * @param column what stands at the place, with its height taken from the same ground
	 */
	public BiomeSpot expectedAt(
			final double x, final double z, final TerrainColumn column, final HeightField ground) {
		return at(x, z, column, ground, Seaside.UNKNOWN);
	}

	/**
	 * Whether erosion may leave a beach here: whether sea and land meet close by. Needs no ground
	 * solved. Most such places get none.
	 */
	public boolean mayHaveBeach(final double x, final double z) {
		boolean sea = isOpenSea(x, z);

		for (double reach = BEACH_REACH / 2.0; reach <= BEACH_REACH; reach *= 2.0) {
			for (int d = 0; d < DIRECTIONS; d++) {
				double angle = 2.0 * Math.PI * d / DIRECTIONS;

				if (isOpenSea(x + reach * Math.cos(angle), z + reach * Math.sin(angle)) != sea) {
					return true;
				}
			}
		}

		return false;
	}

	private boolean isOpenSea(final double x, final double z) {
		return uplift.heightAt(x, z) < uplift.seaLevel() && !drainage.isCutOff(x, z);
	}

	private BiomeSpot at(
			final double x, final double z, final TerrainColumn column, final HeightField ground,
			final Seaside sea) {
		double clumps = ragged.sample(x, z);
		double nearX = x + WANDER_BLOCKS * wander.sample(x, z) + RAGGED_BLOCKS * clumps;
		double nearZ = z + WANDER_BLOCKS * wander.sample(x + OTHER_AXIS, z)
				+ RAGGED_BLOCKS * ragged.sample(x + OTHER_AXIS, z);
		boolean wet = column.isUnderWater();
		double height = wet ? column.waterLevel() : ground.heightAt(nearX, nearZ);

		LocalClimate climate = rocks.climateAt(nearX, nearZ);
		double mixed = mix.sample(x, z);
		TemperatureBand warmth = TemperatureBand.of(
				climate.seaTemperature() - temperature.cooling(height) + MIX_CELSIUS * mixed);
		double raining = rain.at(nearX, nearZ) * (1.0 + MIX_RAIN * mixed);
		RainBand rainfall = RainBand.of(raining);
		double rank = variantSpread.uniform(variant.sample(nearX, nearZ));

		if (wet) {
			return choose(water(x, z, column), warmth, rainfall, rank);
		}

		Landform landform = Landform.of(uplift.sample(nearX, nearZ));
		List<Place> places = special(x, z, column, ground, sea, landform, rainfall, clumps);

		if (raining > WETLAND_RAIN && level.reliefAt(nearX, nearZ) < WETLAND_RELIEF) {
			places.add(Place.WETLAND);
		}

		for (Place place : places) {
			BiomeSpot spot = choose(place, warmth, rainfall, rank);

			if (!spot.biome().equals(BiomeTable.SURFACE)
					&& !(sea.shore() == Shore.SHELTERED && BEACHES.contains(spot.biome()))) {
				return spot;
			}
		}

		return choose(Place.of(landform), warmth, rainfall, rank);
	}

	/** What the place is besides its landform, the most telling first. */
	private List<Place> special(
			final double x, final double z, final TerrainColumn column, final HeightField ground,
			final Seaside sea, final Landform landform, final RainBand rainfall, final double clumps) {
		List<Place> places = new ArrayList<>();
		double wetHeight = WET_HEIGHT * (1.0 + WET_RAGGED * clumps);

		if (landform == Landform.SEA_FLOOR && isSmallAndRemote(x, z)) {
			places.add(Place.REMOTE);
		}

		switch (sea.shore()) {
			case BEACH -> places.add(Place.BEACH);
			case SHELTERED, SHELTERED_BEACH -> places.add(Place.SHELTERED);
			case ROCKY -> places.add(Place.ROCKY);
			case NONE -> { }
		}

		if (drainage.playaAt(x, z)) {
			places.add(Place.PLAYA);
		}

		addLakeShore(places, x, z, column.surface() - wetHeight);

		if (isRiverPlain(column.river(), column.surface() - wetHeight, clumps)) {
			places.add(Place.RIVERBANK);
		}

		if (isSteep(x, z, column.surface(), ground)) {
			places.add(Place.STEEP);
		}

		if (rainfall.compareTo(RainBand.VERY_DRY) <= 0 && sea.inland() < FOG_REACH
				&& column.surface() < FOG_HEIGHT && air.at(x, z).humidity() > FOG_HUMIDITY) {
			places.add(Place.FOGCOAST);
		}

		return places;
	}

	/** @param reached level the water has to stand at to keep this ground wet */
	private void addLakeShore(
			final List<Place> places, final double x, final double z, final double reached) {
		for (int d = 0; d < DIRECTIONS; d++) {
			double angle = 2.0 * Math.PI * d / DIRECTIONS;
			double lakeX = x + LAKE_SHORE * Math.cos(angle);
			double lakeZ = z + LAKE_SHORE * Math.sin(angle);
			double level = drainage.lakeSurfaceAt(lakeX, lakeZ);

			if (level != DrainageSample.NO_LAKE && level > reached) {
				places.add(drainage.terminalLakeAt(lakeX, lakeZ) ? Place.SALTSHORE : Place.LAKESHORE);

				return;
			}
		}
	}

	private static boolean isRiverPlain(
			final RiverSample river, final double reached, final double clumps) {
		return river.level() > reached
				&& river.edge() < Math.min(PLAIN_MOST, PLAIN_LEAST + PLAIN_WIDTHS * river.width())
						* (1.0 + WET_RAGGED * clumps);
	}

	/** Whether the ground falls or rises steeply to any side. Across a sharp crest it does to two. */
	private static boolean isSteep(
			final double x, final double z, final double surface, final HeightField ground) {
		return Math.hypot(
				Math.max(Math.abs(ground.heightAt(x + STEEP_REACH, z) - surface),
						Math.abs(ground.heightAt(x - STEEP_REACH, z) - surface)),
				Math.max(Math.abs(ground.heightAt(x, z + STEEP_REACH) - surface),
						Math.abs(ground.heightAt(x, z - STEEP_REACH) - surface)))
				> STEEP_RISE * STEEP_REACH;
	}

	/** Whether the sea lies close on nearly every side, and no continent within a long way. */
	private boolean isSmallAndRemote(final double x, final double z) {
		int landward = 0;

		for (int d = 0; d < DIRECTIONS; d++) {
			double angle = 2.0 * Math.PI * d / DIRECTIONS;
			double east = Math.cos(angle);
			double south = Math.sin(angle);

			if (uplift.heightAt(x + SMALL_ISLAND * east, z + SMALL_ISLAND * south) > uplift.seaLevel()) {
				landward++;
			}

			if (uplift.sample(x + FAR_FROM_LAND * east, z + FAR_FROM_LAND * south)
					.region().region().type() != RegionType.OCEAN_FLOOR) {
				return false;
			}
		}

		return landward <= 1;
	}

	private Place water(final double x, final double z, final TerrainColumn column) {
		if (column.river().onWater()) {
			return Place.RIVER;
		}

		if (drainage.lakeSurfaceAt(x, z) > column.surface()) {
			return drainage.terminalLakeAt(x, z) ? Place.SALTLAKE : Place.LAKE;
		}

		return column.waterLevel() - column.surface() > DEEP_SEA ? Place.DEEP : Place.SHALLOW;
	}

	/** @param rank share of the world whose noise for variants is lower than here */
	private BiomeSpot choose(
			final Place place, final TemperatureBand warmth, final RainBand rain, final double rank) {
		BiomeTable.Row row = table.at(place, warmth, rain);
		double share = row.variant().equals(RAREST) ? RAREST_SHARE : VARIANT_SHARE;

		return new BiomeSpot(rank > 1.0 - share ? row.variant() : row.biome(), place, warmth, rain);
	}
}
