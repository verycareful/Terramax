package com.fury.terramax.core.world;

import com.fury.terramax.core.climate.ClimateSettings;
import com.fury.terramax.core.climate.MoistureSettings;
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
		DrainageSettings drainage) {

	public static WorldSettings defaults() {
		return new WorldSettings(
				PlateMapSettings.defaults(), RegionSettings.defaults(),
				TerrainSettings.defaults(), ClimateSettings.defaults(),
				MoistureSettings.defaults(), DrainageSettings.defaults());
	}
}
