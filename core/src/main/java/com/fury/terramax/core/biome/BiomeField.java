package com.fury.terramax.core.biome;

import com.fury.terramax.core.climate.LocalClimate;
import com.fury.terramax.core.climate.RainBand;
import com.fury.terramax.core.climate.TemperatureBand;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.erosion.RockField;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.terrain.Landform;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.terrain.UpliftHeight;
import com.fury.terramax.core.util.Equaliser;
import com.fury.terramax.core.util.FractalNoise2D;

/**
 * Chooses the biome of a column from what the ground there is, how warm it is and how much rain
 * falls.
 *
 * <p>The climate is the one that lays grass, sand and snow, so a biome's edge lies where the
 * cover changes. Each column takes after a place a little way off, in broad bends and in clumps,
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

	private final BiomeTable table = BiomeTable.standard();
	private final UpliftHeight uplift;
	private final DrainageMap drainage;
	private final RockField rocks;
	private final TemperatureField temperature;
	private final FractalNoise2D wander;
	private final FractalNoise2D ragged;
	private final FractalNoise2D mix;
	private final FractalNoise2D variant;
	private final Equaliser variantSpread;

	public BiomeField(
			final long seed, final UpliftHeight uplift, final DrainageMap drainage,
			final RockField rocks, final TemperatureField temperature) {
		this.uplift = uplift;
		this.drainage = drainage;
		this.rocks = rocks;
		this.temperature = temperature;
		this.wander = FractalNoise2D.standard(seed ^ SALT_WANDER, 3, WANDER_WIDTH);
		this.ragged = FractalNoise2D.standard(seed ^ SALT_RAGGED, 2, RAGGED_WIDTH);
		this.mix = FractalNoise2D.standard(seed ^ SALT_MIX, 3, MIX_WIDTH);
		this.variant = FractalNoise2D.standard(seed ^ SALT_VARIANT, 3, VARIANT_SPACING);
		this.variantSpread = Equaliser.calibrate(variant, seed ^ SALT_VARIANT, VARIANT_SPAN);
	}

	/**
	 * @param column what the terrain gave for this place
	 * @param ground heights of the same terrain
	 */
	public BiomeSpot at(
			final double x, final double z, final TerrainColumn column, final HeightField ground) {
		double nearX = x + WANDER_BLOCKS * wander.sample(x, z) + RAGGED_BLOCKS * ragged.sample(x, z);
		double nearZ = z + WANDER_BLOCKS * wander.sample(x + OTHER_AXIS, z)
				+ RAGGED_BLOCKS * ragged.sample(x + OTHER_AXIS, z);
		boolean wet = column.isUnderWater();
		double height = wet ? column.waterLevel() : ground.heightAt(nearX, nearZ);

		LocalClimate climate = rocks.climateAt(nearX, nearZ);
		double mixed = mix.sample(x, z);
		TemperatureBand warmth = TemperatureBand.of(
				climate.seaTemperature() - temperature.cooling(height) + MIX_CELSIUS * mixed);
		RainBand rain = RainBand.of(climate.rain() * (1.0 + MIX_RAIN * mixed));
		double rank = variantSpread.uniform(variant.sample(nearX, nearZ));

		if (wet) {
			return choose(water(x, z, column), warmth, rain, rank);
		}

		if (drainage.playaAt(x, z)) {
			BiomeSpot floor = choose(Place.PLAYA, warmth, rain, rank);

			if (!floor.biome().equals(BiomeTable.SURFACE)) {
				return floor;
			}
		}

		return choose(Place.of(Landform.of(uplift.sample(nearX, nearZ))), warmth, rain, rank);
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
