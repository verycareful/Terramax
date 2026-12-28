package com.fury.terramax.client.debug;

import com.fury.terramax.core.climate.Moisture;
import com.fury.terramax.core.climate.RainBand;
import com.fury.terramax.core.climate.SurfaceClimate;
import com.fury.terramax.core.climate.TemperatureBand;
import com.fury.terramax.core.climate.Wind;
import com.fury.terramax.core.erosion.Frost;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.region.RegionSample;
import com.fury.terramax.core.terrain.TectonicHeight;
import com.fury.terramax.core.terrain.TerrainColumn;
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
	/** The eight winds, by where they blow to, clockwise from +X. */
	private static final String[] HEADINGS = {
			"east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"};

	private static final double PERCENT = 100.0;

	private PlaceReport() {
	}

	/** Takes seconds where the ground is yet to be solved. */
	static List<String> of(final TerrainColumns columns, final BlockPos feet) {
		TerrainColumn column = columns.at(feet.getX(), feet.getZ());
		List<String> lines = new ArrayList<>();
		addClimate(lines, columns.world(), column, feet);
		addLandform(lines, column);
		addGround(lines, columns, column, feet);
		addWater(lines, column);

		return List.copyOf(lines);
	}

	private static void addClimate(
			final List<String> lines, final TerramaxWorld world, final TerrainColumn column,
			final BlockPos feet) {
		SurfaceClimate climate = new SurfaceClimate(
				world.settings().climate(), world.temperature(), world.gatingMoisture());
		double latitude = climate.latitude(feet.getZ());
		double celsius = climate.at(feet.getX(), feet.getZ(), column.surface());
		Moisture air = world.gatingMoisture().at(feet.getX(), feet.getZ());
		Wind wind = world.wind().at(feet.getX(), feet.getZ(), latitude);

		lines.add(line("Climate: %.1f C (%s), rain %.4f (%s), humidity %.0f%%",
				celsius, name(TemperatureBand.of(celsius)),
				air.precipitation(), name(RainBand.of(air.precipitation())),
				air.humidity() * PERCENT));
		lines.add(line("Way from equator to pole: %.0f%%, wind to the %s, speed %.2f",
				latitude * PERCENT, heading(wind), wind.speed()));
	}

	private static void addLandform(final List<String> lines, final TerrainColumn column) {
		TectonicHeight.Sample tectonic = column.uplift().tectonic();
		RegionSample region = column.uplift().region();

		lines.add(line("Region: %s, next is %s in %.0f blocks",
				name(region.region().type()), name(region.neighbour().type()),
				region.boundaryDistance()));
		lines.add(line("Range: %s, raised %.0f (volcano %.0f, plateau %.0f of it)",
				name(column.rangeType()), tectonic.relief(), tectonic.hotspot(), column.plateau()));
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

	private static void addWater(final List<String> lines, final TerrainColumn column) {
		DrainageSample drainage = column.drainage();
		RiverSample river = column.river();

		lines.add(column.isDry() ? "Water here: none"
				: line("Water here: up to y %.1f", gameY(column.waterLevel())));
		lines.add(river.distance() == RiverSample.NONE.distance() ? "River: none near"
				: line("River: %s, y %.1f",
						river.onWater() ? "here" : line("bank in %.0f blocks", river.edge()),
						gameY(river.level())));

		// The drainage also has channels too small to hold water, so it is no list of rivers.
		lines.add(drainage.hasChannel()
				? line("Drains to a channel %.0f blocks away, order %d, flow %.3f, %s",
						drainage.distance(), drainage.order(), drainage.discharge(),
						drainage.endorheic() ? "never reaches the sea" : "reaches the sea")
				: "Drains to no channel");
	}

	private static double gameY(final double aboveSea) {
		return aboveSea + DimensionBounds.SEA_LEVEL;
	}

	private static String heading(final Wind wind) {
		int eighth = (int) Math.round(wind.bearing() / (2.0 * Math.PI) * HEADINGS.length);

		return HEADINGS[Math.floorMod(eighth, HEADINGS.length)];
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
