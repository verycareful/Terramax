package com.fury.terramax.core.world;

import com.fury.terramax.core.climate.ClimateSettings;
import com.fury.terramax.core.climate.MoistureSettings;
import com.fury.terramax.core.erosion.ErosionSettings;
import com.fury.terramax.core.fluvial.DrainageSettings;
import com.fury.terramax.core.plate.PlateMapSettings;
import com.fury.terramax.core.region.RegionSettings;
import com.fury.terramax.core.terrain.TerrainSettings;

/** Every setting a world is built from. With a seed, it determines the world completely. */
public record WorldSettings(
		PlateMapSettings plates,
		RegionSettings regions,
		TerrainSettings terrain,
		ClimateSettings climate,
		MoistureSettings moisture,
		DrainageSettings drainage,
		ErosionSettings erosion) {

	public WorldSettings {
		if (drainage.channelFlow() > erosion.rivers().minDischarge()) {
			throw new IllegalArgumentException(
					"every river that holds the ground must be a channel, or erosion will miss it");
		}
	}

	/**
	 * The generation version that new worlds are created with.
	 *
	 * <p>A world keeps the version it was created with, so terrain already explored never
	 * changes under a player. Any change to the finished surface takes the next number and
	 * leaves the earlier numbers building what they always built.
	 */
	public static final int CURRENT_GENERATION_VERSION = 1;

	/** The settings a world of the given generation version is built from. */
	public static WorldSettings forGenerationVersion(final int version) {
		if (version != CURRENT_GENERATION_VERSION) {
			throw new IllegalArgumentException("Unknown generation version " + version
					+ ", this build knows " + CURRENT_GENERATION_VERSION);
		}

		return defaults();
	}

	public static WorldSettings defaults() {
		return new WorldSettings(
				PlateMapSettings.defaults(), RegionSettings.defaults(),
				TerrainSettings.defaults(), ClimateSettings.defaults(),
				MoistureSettings.defaults(), DrainageSettings.defaults(),
				ErosionSettings.defaults());
	}
}
