// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import com.fury.terramax.core.biome.BiomeField;
import com.fury.terramax.core.climate.Latitude;
import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.MoistureSettings;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.climate.WindField;
import com.fury.terramax.core.erosion.ErodedGround;
import com.fury.terramax.core.erosion.ErodedWindow;
import com.fury.terramax.core.erosion.ErosionSettings;
import com.fury.terramax.core.erosion.WindowSolver;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.StreamMap;
import com.fury.terramax.core.plate.PlateMap;
import com.fury.terramax.core.region.RegionClimate;
import com.fury.terramax.core.region.RegionMap;
import com.fury.terramax.core.terrain.GriddedHeight;
import com.fury.terramax.core.terrain.TectonicHeight;
import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.terrain.UpliftHeight;
import com.fury.terramax.core.util.SolvedFiles;
import com.fury.terramax.core.watch.LandWatch;
import java.io.IOException;
import java.nio.file.Path;
import java.util.function.BiConsumer;

/**
 * One world, assembled from a seed and its settings.
 *
 * <p>The only place the layers are wired together, so the game and the simulator
 * describe the same world for the same seed. The seed is the world seed itself: nothing
 * derives a second one from it.
 *
 * <p>Always describes the same ground, and is safe to share between threads.
 *
 * @param gatingMoisture the coarse moisture lattice that regions read
 * @param terrain        the finished surface
 * @param roughTerrain   the same ground eroded on the coarsest grid alone. For searches over
 *                       wide areas: it can be tens of blocks off, so check what it finds
 * @param biomes         the biome of each column of either terrain
 * @param watch          what is being made of the terrain at the moment
 */
public record TerramaxWorld(
		long seed, WorldSettings settings, Latitude latitude,
		PlateMap plates, TectonicHeight tectonic,
		TemperatureField temperature, WindField wind, MoistureField gatingMoisture,
		RegionMap regions, UpliftHeight uplift,
		DrainageMap drainage,
		TerrainHeight terrain, TerrainHeight roughTerrain, BiomeField biomes, LandWatch watch) {

	private static final String GROUND_FOLDER = "windows";
	private static final String RIVERS_FOLDER = "rivers";

	/**
	 * Rain at or below which the ground counts as fully arid.
	 *
	 * <p>Both thresholds are read off the climate transect rather than chosen. The
	 * subtropical dry belt sits at or near zero and a wet windward slope reaches past
	 * 0.02, so this pair spans the range that actually occurs and puts the mixed band
	 * where most of the world is not.
	 */
	private static final double DRY_RAIN_RATE = 0.002;

	/** Rain at or above which the ground counts as fully humid. */
	private static final double WET_RAIN_RATE = 0.014;

	/** Spacing of the heights that bend the wind bringing rivers their rain. */
	private static final double WIND_GRID_BLOCKS = 1_000.0;

	/**
	 * Builds the world in dependency order, which is also causal order.
	 *
	 * <p>Tectonics, then the climate they drive, then the regions that climate
	 * decides, then the rivers, then the finished surface. Every arrow points one way:
	 * wind and moisture read {@link TectonicHeight} rather than the finished surface,
	 * because the finished surface depends on rivers and rivers on moisture.
	 */
	public static TerramaxWorld create(final long seed, final WorldSettings settings) {
		PlateMap plates = new PlateMap(seed, settings.plates());
		TectonicHeight tectonic = new TectonicHeight(seed, plates, settings.terrain());

		Latitude latitude = new Latitude(seed, settings.climate().bandHeightBlocks());
		TemperatureField temperature = new TemperatureField(seed, settings.climate(), latitude);
		WindField wind = new WindField(latitude, tectonic);

		// Regions are gated on how much rain reaches them, read from one fixed coarse
		// lattice: what the ground is made of must not depend on who is asking.
		MoistureSettings moisture = settings.moisture();
		MoistureField gating = new MoistureField(
				settings.climate(), moisture.withLatticeSpacing(moisture.gatingLatticeBlocks()),
				temperature, wind, tectonic, settings.plates().seaLevel());

		RegionMap regions = new RegionMap(seed, settings.regions(),
				RegionClimate.fromPrecipitation(gating, DRY_RAIN_RATE, WET_RAIN_RATE));

		// Uplift is the budget: crust base, boundary relief and region relief, with
		// nothing eroded away. Drainage routes over it.
		UpliftHeight uplift = new UpliftHeight(seed, tectonic, regions, settings.terrain());

		// Rivers follow the air to every block of their climate, so wide that most of the work is
		// asking which way the land leans. The wind only heeds what is thousands of blocks wide, and
		// a grid gives it that. The air's own climbs stay exact: smoothed ones wring out less rain.
		MoistureField riverAir = new MoistureField(
				settings.climate(), moisture, temperature,
				new WindField(latitude, new GriddedHeight(tectonic, WIND_GRID_BLOCKS)),
				tectonic, settings.plates().seaLevel());

		// Routes the full uplift surface, where a plateau does redirect a river.
		LandWatch watch = new LandWatch();
		DrainageMap drainage = new DrainageMap(
				seed, uplift, riverAir, temperature, settings.drainage(), watch);

		// Erosion wears the two sides of a range differently, so it reads rain on the ordinary
		// lattice: the gating one is too coarse to tell them apart.
		MoistureField rain = new MoistureField(
				settings.climate(), moisture, temperature, wind, tectonic,
				settings.plates().seaLevel());
		ErosionSettings erosion = settings.erosion();
		WindowSolver solver = new WindowSolver(
				seed, uplift, drainage, rain, temperature, wind, erosion, watch);

		return new TerramaxWorld(
				seed, settings, latitude, plates, tectonic, temperature, wind, gating, regions,
				uplift, drainage,
				new TerrainHeight(seed, uplift, drainage,
						ErodedGround.fine(seed, solver::solve, drainage, erosion.window(), watch),
						solver.rocks(), solver.covers()),
				new TerrainHeight(seed, uplift, drainage,
						ErodedGround.rough(solver::solveRoughly, drainage, erosion.rough()),
						solver.rocks(), solver.covers()),
				new BiomeField(seed, uplift, drainage, solver.rocks(), temperature, gating, rain), watch);
	}

	/**
	 * Has all ground of a square solved, with its rivers and streams, and waits for it.
	 *
	 * @param reach blocks from the middle of the square to its sides
	 */
	public void solveAround(final double x, final double z, final double reach) {
		ErosionSettings.Window window = settings.erosion().window();
		// The ground of a square asks for windows further out, and each window for the rivers around it.
		double rivers = reach + StreamMap.reach() + 2.0 * window.spacing() + window.fineMargin() + window.wideMargin();
		watch.expect(drainage.unsolvedWithin(x - rivers, z - rivers, x + rivers, z + rivers),
				terrain.windowsAround(x, z, reach));
		terrain.solveAround(x, z, reach);
	}

	/**
	 * Keeps eroded ground and rivers in a folder from now on, and reads back what is there. Close
	 * the files before the folder is given up.
	 *
	 * @param trouble told of files that cannot be used or written
	 */
	public WorldFiles keepSolvedIn(
			final Path folder, final BiConsumer<String, IOException> trouble) throws IOException {
		String decidedBy = CodeFingerprint.read() + "\n" + settings;
		WorldFiles files = new WorldFiles(
				SolvedFiles.open(folder.resolve(GROUND_FOLDER), seed, decidedBy,
						ErodedWindow.format(seed), trouble),
				SolvedFiles.open(folder.resolve(RIVERS_FOLDER), seed, decidedBy,
						drainage.format(), trouble));
		terrain.keepIn(files.ground());
		drainage.keepIn(files.rivers());

		return files;
	}
}
