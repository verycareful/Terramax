// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.sim;

import com.fury.terramax.core.climate.ClimateSettings;
import com.fury.terramax.core.climate.Latitude;
import com.fury.terramax.core.climate.MoistureSettings;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.climate.WindField;
import com.fury.terramax.core.erosion.ErosionSettings;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSettings;
import com.fury.terramax.core.plate.PlateMap;
import com.fury.terramax.core.plate.PlateMapSettings;
import com.fury.terramax.core.region.RegionMap;
import com.fury.terramax.core.region.RegionSettings;
import com.fury.terramax.core.terrain.CarvedHeight;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.terrain.TerrainSettings;
import com.fury.terramax.core.terrain.UpliftHeight;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.core.world.WorldSettings;

/**
 * Owns the simulator's settings and the world built from them.
 *
 * <p><b>Why this exists.</b> The viewer previously took three independent suppliers
 * and called all three per render, and the terrain supplier internally built its own
 * plate map. So every frame constructed two {@link PlateMap} instances and ran
 * {@code calibrateContinentThreshold} twice, which is 4,096 noise evaluations each
 * time, including on every step of a drag.
 *
 * <p>The fix is one owner. Settings change, the world is rebuilt once, and readers
 * take an immutable {@link Snapshot} that cannot change under them mid-render.
 *
 * <p>Rebuilding rather than mutating is deliberate and unchanged from before:
 * {@code PlateMap} calibrates its land threshold at construction, so a mutable
 * settings object would leave that calibration stale and silently wrong.
 */
public final class TerrainModel {
	private long seed;
	private PlateMapSettings plateSettings;
	private RegionSettings regionSettings;
	private TerrainSettings terrainSettings;
	private ClimateSettings climateSettings;
	private MoistureSettings moistureSettings;
	private DrainageSettings drainageSettings;
	private ErosionSettings erosionSettings;

	private Snapshot snapshot;

	public TerrainModel(final long seed) {
		this.seed = seed;
		this.plateSettings = PlateMapSettings.defaults();
		this.regionSettings = RegionSettings.defaults();
		this.terrainSettings = TerrainSettings.defaults();
		this.climateSettings = ClimateSettings.defaults();
		this.moistureSettings = MoistureSettings.defaults();
		this.drainageSettings = DrainageSettings.defaults();
		this.erosionSettings = ErosionSettings.defaults();

		rebuild();
	}

	/**
	 * One consistent view of the world.
	 *
	 * <p>A render thread takes one of these and holds it. Without that, a settings
	 * change mid-render would leave the plate map and the terrain disagreeing about
	 * what world they are describing.
	 *
	 * @param erosionCell blocks between nodes of the finest erosion grid
	 */
	public record Snapshot(
			PlateMap plates, RegionMap regions, TerrainHeight terrain,
			Latitude latitude, TemperatureField temperature, WindField wind, MoistureScale moisture,
			UpliftHeight uplift, DrainageMap drainage,
			CarvedHeight coarseTerrain, double erosionCell) {

		/**
		 * The surface at a resolution suited to the view.
		 *
		 * <p>Erosion is solved in windows that take seconds each, so only a view fine
		 * enough to show its smallest grid cell asks for it. Such a view spans a few
		 * windows; one pixel per hundred blocks would span thousands.
		 */
		public HeightField terrainFor(final double blocksPerPixel) {
			return erosionVisibleAt(blocksPerPixel) ? terrain : coarseTerrain;
		}

		/**
		 * The surface for a view that wants elevation rather than drainage.
		 *
		 * <p>Like {@link #terrainFor}, with a third rung for the widest views: once a pixel
		 * is wider than the valley a channel cuts, what is left is the uncarved uplift
		 * surface, which needs no rivers at all. At 840,000 blocks across 96 pixels
		 * the carved surface took 88.9 seconds against 11.5 without, for valleys far too
		 * narrow to occupy a pixel.
		 *
		 * <p>Not for the drainage layers. Basins, discharge, lakes and incision are about
		 * the carve, so they ask {@link #terrainFor} and pay for it at every scale.
		 */
		public HeightField surfaceFor(final double blocksPerPixel) {
			if (erosionVisibleAt(blocksPerPixel)) {
				return terrain;
			}

			return blocksPerPixel <= drainage.channelVisibleBelowBlocks() ? coarseTerrain : uplift;
		}

		/** True where {@link #terrainFor} returns the finished, eroded ground. */
		public boolean erosionVisibleAt(final double blocksPerPixel) {
			return blocksPerPixel <= erosionCell;
		}

		/** Names what {@link #surfaceFor} returns, so that a picture can say what it shows. */
		public String surfaceName(final double blocksPerPixel) {
			if (erosionVisibleAt(blocksPerPixel)) {
				return "eroded";
			}

			return blocksPerPixel <= drainage.channelVisibleBelowBlocks()
					? "rivers only, not eroded" : "uplift only, no rivers";
		}

		/**
		 * The surface without erosion.
		 *
		 * <p>For anything that walks a wide area: statistics grids, feature searches,
		 * transects. Each sample would otherwise wait for erosion windows of its own.
		 */
		public CarvedHeight coarse() {
			return coarseTerrain;
		}
	}

	public Snapshot snapshot() {
		return snapshot;
	}

	public long seed() {
		return seed;
	}

	public PlateMapSettings plateSettings() {
		return plateSettings;
	}

	public RegionSettings regionSettings() {
		return regionSettings;
	}

	public TerrainSettings terrainSettings() {
		return terrainSettings;
	}

	public void setSeed(final long newSeed) {
		this.seed = newSeed;
		rebuild();
	}

	public void setPlateSettings(final PlateMapSettings settings) {
		this.plateSettings = settings;
		rebuild();
	}

	public void setRegionSettings(final RegionSettings settings) {
		this.regionSettings = settings;
		rebuild();
	}

	public void setTerrainSettings(final TerrainSettings settings) {
		this.terrainSettings = settings;
		rebuild();
	}

	public ClimateSettings climateSettings() {
		return climateSettings;
	}

	public void setClimateSettings(final ClimateSettings settings) {
		this.climateSettings = settings;
		rebuild();
	}

	public MoistureSettings moistureSettings() {
		return moistureSettings;
	}

	public void setMoistureSettings(final MoistureSettings settings) {
		this.moistureSettings = settings;
		rebuild();
	}

	public WorldSettings settings() {
		return new WorldSettings(
				plateSettings, regionSettings, terrainSettings,
				climateSettings, moistureSettings, drainageSettings, erosionSettings);
	}

	/** Builds the world through {@code core}, then adds what only a viewer needs. */
	private void rebuild() {
		TerramaxWorld world = TerramaxWorld.create(seed, settings());

		MoistureScale moisture = new MoistureScale(
				climateSettings, moistureSettings, world.temperature(), world.wind(),
				world.tectonic(), plateSettings.seaLevel(), world.gatingMoisture());

		this.snapshot = new Snapshot(
				world.plates(), world.regions(), world.terrain(),
				world.latitude(), world.temperature(), world.wind(), moisture,
				world.uplift(), world.drainage(),
				new CarvedHeight(seed, world.uplift(), world.drainage(), terrainSettings),
				erosionSettings.fine().cell());
	}
}
