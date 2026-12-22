package com.fury.terramax.sim;

import com.fury.terramax.core.climate.ClimateSettings;
import com.fury.terramax.core.climate.MoistureSettings;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.climate.WindField;
import com.fury.terramax.core.erosion.ErosionSettings;
import com.fury.terramax.core.fluvial.BasinIndex;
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
	 */
	public record Snapshot(
			PlateMap plates, RegionMap regions, TerrainHeight terrain,
			TemperatureField temperature, WindField wind, MoistureScale moisture,
			UpliftHeight uplift, BasinIndex basins, DrainageMap drainage,
			long seedForCreeks, CarvedHeight coarseTerrain) {

		/**
		 * The surface at a resolution suited to the view.
		 *
		 * <p>Wide views get a surface without tier 3 creeks, because a creek is a few
		 * blocks across and a continental pixel is 820, so none of them can be drawn.
		 * Building them anyway cost seven minutes for one render.
		 *
		 * <p>Exactly what {@code MoistureScale.forResolution} does, and for the same
		 * reason. The world does not change; the question asked of it does.
		 */
		public HeightField terrainFor(final double blocksPerPixel) {
			return blocksPerPixel <= drainage.creekVisibleBelowBlocks() ? terrain : coarseTerrain;
		}

		/**
		 * The surface for a view that wants elevation rather than drainage.
		 *
		 * <p>Three rungs where {@link #terrainFor} has two, and the third is the one
		 * that matters for a wide view. Creeks go once a pixel is wider than a creek.
		 * Channels go once a pixel is wider than the valley a channel cuts, and what is
		 * left is the uncarved uplift surface, which costs no basin solves at all.
		 *
		 * <p><b>The carve was 87 percent of a continental render's cost and none of its
		 * content.</b> At 840,000 blocks across 96 pixels a pixel covers 8,750 blocks:
		 * the same window took 88.9 seconds carved against 11.5 for a layer asking for
		 * no drainage, at identical sample count. That work produced valleys far too
		 * narrow to occupy a pixel.
		 *
		 * <p>Not for the drainage layers. Basins, discharge, lakes and incision are
		 * about the carve, so they keep asking {@link #terrainFor} and keep paying for
		 * it. A render of the basin map at continental scale is slow because that is
		 * genuinely the question, which is the opposite of this case.
		 */
		public HeightField surfaceFor(final double blocksPerPixel) {
			if (blocksPerPixel <= drainage.creekVisibleBelowBlocks()) {
				return terrain;
			}

			return blocksPerPixel <= drainage.channelVisibleBelowBlocks() ? coarseTerrain : uplift;
		}

		/** True where {@link #surfaceFor} would return ground no river has touched. */
		public boolean carveVisibleAt(final double blocksPerPixel) {
			return blocksPerPixel <= drainage.channelVisibleBelowBlocks();
		}

		/**
		 * The surface without tier 3 creeks.
		 *
		 * <p>For anything that walks a wide area at coarse spacing: statistics grids,
		 * feature searches, transects. Those step thousands of blocks between samples, so
		 * a creek a few blocks wide cannot affect what they measure, but building every
		 * creek they pass over dominates their cost.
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
				world.temperature(), world.wind(), moisture,
				world.uplift(), world.basins(), world.drainage(), seed,
				new CarvedHeight(seed, world.uplift(), world.drainage(), terrainSettings));
	}
}
