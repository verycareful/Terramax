// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.debug;

import com.fury.terramax.core.biome.BiomeSpot;
import com.fury.terramax.core.climate.LocalClimate;
import com.fury.terramax.core.climate.Moisture;
import com.fury.terramax.core.climate.RainBand;
import com.fury.terramax.core.climate.SurfaceClimate;
import com.fury.terramax.core.climate.TemperatureBand;
import com.fury.terramax.core.climate.Wind;
import com.fury.terramax.core.erosion.Frost;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.fluvial.RiversBeside;
import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.plate.CrustType;
import com.fury.terramax.core.region.RegionSample;
import com.fury.terramax.core.terrain.Landform;
import com.fury.terramax.core.terrain.TectonicHeight;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.world.DimensionBounds;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.worldgen.TerrainColumns;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import net.minecraft.core.BlockPos;

/**
 * What the terrain knows about one place, as lines of text.
 *
 * <p>Describes the ground as it was generated, whatever has been built or dug since. Heights are
 * given as the game counts them.
 */
final class PlaceReport {
	private static final double PERCENT = 100.0;

	private PlaceReport() {
	}

	/** Takes seconds where the ground is yet to be solved. */
	static List<String> of(final TerrainColumns columns, final BlockPos feet) {
		TerrainColumn column = columns.at(feet.getX(), feet.getZ());
		List<String> lines = new ArrayList<>();
		addClimate(lines, columns.world(), column, feet);
		addBiome(lines, columns.biomeAt(feet.getX(), feet.getZ()));
		addLandform(lines, columns.world(), column, feet);
		addGround(lines, columns, column, feet);
		addWater(lines, columns.world(), column, feet);

		return List.copyOf(lines);
	}

	private static void addClimate(
			final List<String> lines, final TerramaxWorld world, final TerrainColumn column,
			final BlockPos feet) {
		LocalClimate climate = world.terrain().climateAt(feet.getX(), feet.getZ());
		double latitude = new SurfaceClimate(
				world.settings().climate(), world.temperature(), world.gatingMoisture())
				.latitude(feet.getZ());
		double celsius = climate.seaTemperature() - world.temperature().cooling(column.surface());
		Moisture air = world.gatingMoisture().at(feet.getX(), feet.getZ());
		Wind wind = world.wind().at(feet.getX(), feet.getZ(), latitude);

		lines.add(line("Climate: %.1f C (%s), rain %.4f (%s), humidity %.0f%%",
				celsius, name(TemperatureBand.of(celsius)),
				climate.rain(), name(RainBand.of(climate.rain())),
				air.humidity() * PERCENT));
		lines.add(line("Way from equator to pole: %.0f%%, wind to the %s, speed %.2f",
				latitude * PERCENT, Heading.of(wind.eastward(), wind.southward()), wind.speed()));
	}

	/** The row of the table of biomes that applies, which near an edge is that of a place beside. */
	private static void addBiome(final List<String> lines, final BiomeSpot spot) {
		lines.add(line("Biome by the table: %s, for %s, %s, %s",
				spot.biome().replace('_', ' '), name(spot.place()), name(spot.temperature()),
				name(spot.rain())));
	}

	private static void addLandform(
			final List<String> lines, final TerramaxWorld world, final TerrainColumn column,
			final BlockPos feet) {
		TectonicHeight.Sample tectonic = column.uplift().tectonic();
		RegionSample region = column.uplift().region();

		CrustType crust = tectonic.plate().crust().crustType();
		String way = Heading.toward(
				(x, z) -> world.regions().sample(x, z, crust).boundaryDistance(),
				feet.getX(), feet.getZ());

		lines.add("Landform: " + name(Landform.of(column.uplift())));
		lines.add(line("Raised %.0f by %s (volcano %.0f, plateau %.0f of it)",
				tectonic.relief(), name(column.rangeType()), tectonic.hotspot(), column.plateau()));
		lines.add(line("Base terrain: %s, next is %s, %.0f blocks %s",
				name(region.region().type()), name(region.neighbour().type()),
				region.boundaryDistance(), way));
		lines.add(line("Ground y: %.1f, before erosion %.1f",
				gameY(column.surface()), gameY(column.uplift().height())));
	}

	private static void addGround(
			final List<String> lines, final TerrainColumns columns, final TerrainColumn column,
			final BlockPos feet) {
		// In the air, the rock of the ground below.
		Rock rock = columns.rocksAt(feet.getX(), feet.getZ())
				.apply(Math.min(TerrainColumns.middleOf(feet.getY() - 1), column.surface()));
		GroundCover cover = columns.coverAt(feet.getX(), feet.getZ());
		Frost frost = cover.frost();

		lines.add(line("Rock under you: %s, cover: %s, frost: %s",
				name(rock), layer(cover.cover(), cover.depth()), layer(frost.kind(), frost.depth())));
	}

	private static void addWater(
			final List<String> lines, final TerramaxWorld world, final TerrainColumn column,
			final BlockPos feet) {
		lines.add(column.isDry() ? "Water here: none"
				: line("Water here: up to y %.1f", gameY(column.waterLevel())));
		lines.add("River: " + river(world.terrain(), column.river(), feet));
		lines.add("Drains " + drainage(world.drainage(), column.drainage(), feet));
	}

	private static String river(final TerrainHeight ground, final RiverSample river, final BlockPos feet) {
		if (river.distance() == RiverSample.NONE.distance()) {
			return "none near";
		}

		if (river.onWater()) {
			return line("here, y %.1f", gameY(river.level()));
		}

		RiversBeside rivers = ground.riversBeside(feet.getX(), feet.getZ());

		return line("bank %.0f blocks %s, y %.1f", river.edge(),
				Heading.toward((x, z) -> rivers.at(x, z).edge(), feet.getX(), feet.getZ()),
				gameY(river.level()));
	}

	/** Also knows channels too small to hold water, so it is no guide to rivers. */
	private static String drainage(
			final DrainageMap map, final DrainageSample drainage, final BlockPos feet) {
		if (!drainage.hasChannel()) {
			return "to no channel";
		}

		return line("to a channel %.0f blocks %s, order %d, flow %.3f, %s",
				drainage.distance(),
				Heading.toward((x, z) -> map.sample(x, z).distance(), feet.getX(), feet.getZ()),
				drainage.order(), drainage.discharge(),
				drainage.endorheic() ? "never reaches the sea" : "reaches the sea");
	}

	private static double gameY(final double aboveSea) {
		return aboveSea + DimensionBounds.SEA_LEVEL;
	}

	private static String layer(final Enum<?> kind, final double depth) {
		return depth > 0.0 ? line("%s %.1f deep", name(kind), depth) : "none";
	}

	private static String name(final Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT).replace('_', ' ');
	}

	private static String line(final String format, final Object... values) {
		return String.format(Locale.ROOT, format, values);
	}
}
