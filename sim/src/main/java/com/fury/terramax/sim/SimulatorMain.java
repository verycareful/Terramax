// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.sim;

import java.io.IOException;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.imageio.ImageIO;

import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.erosion.LooseGround;
import com.fury.terramax.core.plate.CrustType;
import com.fury.terramax.core.terrain.RangeType;
import com.fury.terramax.core.terrain.TectonicHeight;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.terrain.TerrainSettings;
import com.fury.terramax.core.plate.PlateBoundaryType;
import com.fury.terramax.core.plate.PlateSample;
import com.fury.terramax.core.region.RegionType;
import com.fury.terramax.core.world.SpawnSearch;
import com.fury.terramax.core.world.StartChoice;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.core.world.WorldSettings;
import com.fury.terramax.sim.probe.Probe;
import com.fury.terramax.sim.probe.ProbeContext;
import com.fury.terramax.sim.probe.ProbeRegistry;
import com.fury.terramax.sim.probe.Probes;

/**
 * Entry point for the standalone terrain simulator.
 *
 * <p>The simulator exists because the world's scale makes in-game iteration
 * impractical. Rendering the same maths to a PNG takes a fraction of a second.
 *
 * <p>Two modes. With {@code --viewer} it opens the interactive window. Without, it
 * writes a set of PNGs and prints measurements, which is the mode to use when
 * comparing two builds or checking a change did not break something far from where
 * you were looking.
 *
 * <p>It links {@code :core} only. If this class ever needs something from
 * {@code :mod}, that is a sign terrain maths has leaked into the mod and belongs in
 * {@code :core} instead.
 */
public final class SimulatorMain {
	/** The world every mode describes unless {@code --seed} says otherwise. */
	private static final long DEFAULT_SEED = 1L;

	/** How far around a spawn {@code --spawn} looks for its mountains, in blocks. */
	private static final int SPAWN_VIEW_BLOCKS = 3_000;

	/** Blocks between samples in that look. */
	private static final int SPAWN_VIEW_STEP = 100;
	private static final int IMAGE_PIXELS = 1024;

	/** Wide enough to hold several plates. */
	private static final double CONTINENTAL_SPAN_CELLS = 140.0;

	/** Close enough to inspect a single boundary and individual regions. */
	private static final double LOCAL_SPAN_CELLS = 24.0;

	/** Crust cells crossed by the section. Enough to show several boundaries. */
	private static final double CROSS_SECTION_CELLS = 100.0;

	/**
	 * Samples per axis when hunting for the tallest terrain.
	 *
	 * <p>Coarse on purpose. A range is thousands of blocks wide, so this only has to
	 * land somewhere on one; the close-up then shows the whole thing.
	 */
	private static final int RANGE_SEARCH_GRID = 200;

	/** Width of the range close-up, in crust cells. About one range across. */
	private static final double RANGE_SPAN_CELLS = 4.0;

	/** Columns evaluated before timing starts, so the JIT has compiled the hot path. */
	private static final int WARMUP_COLUMNS = 20_000;

	/** Chunks timed. Enough to average over both plate interiors and margins. */
	private static final int BENCH_CHUNKS = 400;

	/**
	 * Target for one chunk's surface on one thread, in milliseconds.
	 *
	 * <p>Vanilla spends a few milliseconds per chunk on terrain shape. A generator
	 * that wants to keep up with a player flying has to stay in that region once the
	 * worker pool is accounted for.
	 */
	private static final double CHUNK_BUDGET_MS = 5.0;

	/** Span showing several climate bands, so latitude is visible at all. */
	private static final double PLANETARY_SPAN_BLOCKS = 5_000_000.0;

	/** World X the climate transect walks up. */
	private static final double TRANSECT_X = 0.0;

	/** How far north the climate transect walks, covering one full pole to equator. */
	private static final double TRANSECT_SPAN_BLOCKS = 1_200_000.0;

	/** Samples along the climate transect. */
	private static final int TRANSECT_STEPS = 60;

	/** Moisture nodes solved to warm the JIT before the trajectory is timed. */
	private static final int MOISTURE_WARMUP_NODES = 200;

	/** Moisture nodes timed. Each is a full trajectory, so this need not be large. */
	private static final int MOISTURE_BENCH_NODES = 200;

	private static final int CROSS_SECTION_WIDTH = 1600;
	private static final int CROSS_SECTION_HEIGHT = 520;

	/** Timed passes in --cost mode. Enough to see whether a reading is stable. */
	private static final int COST_PASSES = 3;

	/** Samples per axis in the range census. Fine enough to resolve a range's width. */
	private static final int RANGE_PROBE_GRID = 320;

	/**
	 * Probe cells per side of a bucket in {@code --find}.
	 *
	 * <p>Sixteen cells is 42,000 blocks, a few margins across. Wide enough that a
	 * bucket scoring highly is a province rather than one lucky margin, narrow enough
	 * that its centre is somewhere worth pointing a render at.
	 */
	private static final int FIND_BUCKET_CELLS = 16;

	/** Places {@code --find} reports. Enough to pick a second if the first disappoints. */
	private static final int FIND_REPORT_LIMIT = 6;

	/** Samples per axis when measuring the margin envelope. Coarser: it walks every margin. */
	private static final int ENVELOPE_GRID = 160;

	/** Bins across a range's half-width, so the profile shows its shape not its total. */
	private static final int RANGE_PROFILE_BINS = 12;

	/** Continuity walks. Several, so one unlucky line cannot decide the answer. */
	private static final int RANGE_TRANSECTS = 8;

	/** Length of each continuity walk, in blocks, which is also its sample count. */
	private static final int RANGE_TRANSECT_BLOCKS = 20_000;

	/** Spacing between continuity walks, in crust cells. Not a whole number, so they
	 * do not all cross the lattice in the same phase. */
	private static final double RANGE_TRANSECT_GAP_CELLS = 1.7;

	/** A one-block rise this large is a discontinuity, not a slope, so it gets reported. */
	private static final double STEP_REPORT_BLOCKS = 20.0;

	/** Worst steps listed. Enough to see whether they share a cause. */
	private static final int STEP_REPORT_LIMIT = 8;

	private static final Path OUTPUT_DIR = Path.of("build", "renders");

	private SimulatorMain() {
	}

	/** Reads {@code --seed <n>}, which any mode accepts in front of its own arguments. */
	public static void main(final String[] args) throws IOException {
		if (args.length > 1 && args[0].equals("--seed")) {
			run(Long.parseLong(args[1]), tail(args, 2));
		} else {
			run(DEFAULT_SEED, args);
		}
	}

	private static void run(final long seed, final String[] args) throws IOException {
		if (args.length > 1 && args[0].equals("--spawn")) {
			printSpawn(Long.parseLong(args[1]));
			return;
		}

		if (args.length > 2 && args[0].equals("--column")) {
			printColumn(TerramaxWorld.create(seed, WorldSettings.defaults()),
					Double.parseDouble(args[1]), Double.parseDouble(args[2]));
			return;
		}

		if (args.length > 0 && args[0].equals("--viewer")) {
			ViewerFrame.launch(seed);
			return;
		}

		if (args.length > 0 && args[0].equals("--climate-transect")) {
			printClimateTransect(new TerrainModel(seed).snapshot());
			return;
		}

		if (args.length > 0 && args[0].equals("--probes")) {
			listProbes();
			return;
		}

		if (args.length > 1 && args[0].equals("--probe")) {
			runProbes(new TerrainModel(seed), List.of(args[1]), tail(args, 2));
			return;
		}

		// Three passes, because one reading is not a measurement. Two readings of
		// identical code differed by 27 percent across a change that could only have
		// made the work larger, which is how this mode came to exist.
		if (args.length > 0 && args[0].equals("--cost")) {
			TerrainModel costModel = new TerrainModel(seed);

			runProbes(costModel, List.of("chunk-cost"), new String[] {String.valueOf(COST_PASSES)});
			runProbes(costModel, List.of("drainage-cost"), new String[0]);
			return;
		}

		if (args.length > 0 && args[0].equals("--range-probe")) {
			TerrainModel rangeModel = new TerrainModel(seed);

			printRangeHeader(rangeModel);
			runProbes(rangeModel, ProbeRegistry.RANGE_SUITE, new String[0]);
			return;
		}

		if (args.length > 1 && args[0].equals("--find")) {
			runProbes(new TerrainModel(seed), List.of("find"), tail(args, 1));
			return;
		}

		// Split out of the full run because the answer it gives is the one a terrain
		// change is judged on and the renders around it cost a quarter of an hour.
		// Endorheic share and playa share are downstream of terrain shape, so tuning
		// terrain against them means measuring them repeatedly.
		if (args.length > 0 && args[0].equals("--basins")) {
			runProbes(new TerrainModel(seed), List.of("basins"), new String[0]);
			return;
		}

		if (args.length > 3 && args[0].equals("--margins")) {
			runProbes(new TerrainModel(seed), List.of("margins"), tail(args, 1));
			return;
		}

		if (args.length > 3 && args[0].equals("--inspect")) {
			inspect(new TerrainModel(seed).snapshot(),
					Double.parseDouble(args[1]), Double.parseDouble(args[2]),
					Double.parseDouble(args[3]), args.length > 4 ? args[4] : "inspect");
			return;
		}

		TerrainModel model = new TerrainModel(seed);
		TerrainModel.Snapshot world = model.snapshot();

		printConfiguration(model);

		Files.createDirectories(OUTPUT_DIR);

		double spacing = model.plateSettings().crustSpacingBlocks();
		MapView continental = new MapView(0, 0, spacing * CONTINENTAL_SPAN_CELLS, IMAGE_PIXELS);
		MapView local = new MapView(0, 0, spacing * LOCAL_SPAN_CELLS, IMAGE_PIXELS);

		// Wide enough to hold several climate bands. A continental view spans less
		// than one, so the latitudinal gradient is invisible at that scale however
		// correct it is.
		MapView planetary = new MapView(0, 0, PLANETARY_SPAN_BLOCKS, IMAGE_PIXELS);

		writePlates("plates-continental", continental, world, MapRenderer.Layer.PLATES_WITH_EDGES);
		writePlates("crust-type-continental", continental, world, MapRenderer.Layer.CRUST_TYPE);
		writePlates("boundary-type-continental", continental, world, MapRenderer.Layer.BOUNDARY_TYPE);
		writePlates("boundaries-continental", continental, world, MapRenderer.Layer.BOUNDARY_DISTANCE);
		writePlates("plates-local", local, world, MapRenderer.Layer.PLATES_WITH_EDGES);

		writeTerrain("elevation-continental", continental, world,
				MapRenderer.TerrainLayer.ELEVATION_HYPSOMETRIC);
		writeTerrain("elevation-local", local, world,
				MapRenderer.TerrainLayer.ELEVATION_HYPSOMETRIC);
		writeTerrain("elevation-magma-continental", continental, world,
				MapRenderer.TerrainLayer.ELEVATION_MAGMA);
		writeTerrain("elevation-raw-continental", continental, world,
				MapRenderer.TerrainLayer.ELEVATION_RAW);
		writeTerrain("elevation-raw-local", local, world,
				MapRenderer.TerrainLayer.ELEVATION_RAW);
		writeTerrain("region-type-continental", continental, world,
				MapRenderer.TerrainLayer.REGION_TYPE);
		writeTerrain("region-type-local", local, world,
				MapRenderer.TerrainLayer.REGION_TYPE);
		writeTerrain("region-id-local", local, world,
				MapRenderer.TerrainLayer.REGION_ID);
		writeTerrain("temperature-continental", continental, world,
				MapRenderer.TerrainLayer.TEMPERATURE);
		writeTerrain("life-zone-continental", continental, world,
				MapRenderer.TerrainLayer.LIFE_ZONE);
		writeTerrain("wind-continental", continental, world,
				MapRenderer.TerrainLayer.WIND);
		writeTerrain("wind-local", local, world,
				MapRenderer.TerrainLayer.WIND);
		writeTerrain("wind-planetary", planetary, world,
				MapRenderer.TerrainLayer.WIND);
		writeTerrain("life-zone-planetary", planetary, world,
				MapRenderer.TerrainLayer.LIFE_ZONE);

		writeTerrain("precipitation-continental", continental, world,
				MapRenderer.TerrainLayer.PRECIPITATION);
		writeTerrain("precipitation-local", local, world,
				MapRenderer.TerrainLayer.PRECIPITATION);
		writeTerrain("humidity-continental", continental, world,
				MapRenderer.TerrainLayer.HUMIDITY);
		writeTerrain("humidity-local", local, world,
				MapRenderer.TerrainLayer.HUMIDITY);
		writeTerrain("foehn-continental", continental, world,
				MapRenderer.TerrainLayer.FOEHN_WARMING);
		writeTerrain("precipitation-planetary", planetary, world,
				MapRenderer.TerrainLayer.PRECIPITATION);
		writeTerrain("basins-continental", continental, world,
				MapRenderer.TerrainLayer.BASIN_ID);
		writeTerrain("basins-planetary", planetary, world,
				MapRenderer.TerrainLayer.BASIN_ID);
		writeTerrain("drainage-local", local, world,
				MapRenderer.TerrainLayer.DRAINAGE);
		writeTerrain("discharge-local", local, world,
				MapRenderer.TerrainLayer.DISCHARGE);
		writeTerrain("hillslope-local", local, world,
				MapRenderer.TerrainLayer.HILLSLOPE);
		writeTerrain("lakes-local", local, world,
				MapRenderer.TerrainLayer.LAKES);
		writeTerrain("lakes-continental", continental, world,
				MapRenderer.TerrainLayer.LAKES);
		writeTerrain("incision-local", local, world,
				MapRenderer.TerrainLayer.INCISION);

		writeRangeDetail(world, spacing);
		writeCrossSection(world, spacing);

		printStatistics(TerrainStatistics.measure(
				world, continental, WorldBounds.SEA_LEVEL, TerrainStatistics.BATCH_GRID));
		// Through the registry, so the full run and the command line report from one
		// implementation.
		run("chunk-cost", model, continental);
		printMoistureCost(world);
		run("basins", model, continental);
		run("drainage-cost", model, continental);

		System.out.println();
		System.out.println("Wrote to " + OUTPUT_DIR.toAbsolutePath());
	}

	/** Where a new player starts, and whether there is a mountain to see from there. */
	private static void printSpawn(final long seed) {
		TerramaxWorld world = TerramaxWorld.create(seed, WorldSettings.defaults());

		SpawnSearch.find(world, StartChoice.DEFAULT).ifPresentOrElse(spawn -> {
			double highest = Double.NEGATIVE_INFINITY;

			for (int dz = -SPAWN_VIEW_BLOCKS; dz <= SPAWN_VIEW_BLOCKS; dz += SPAWN_VIEW_STEP) {
				for (int dx = -SPAWN_VIEW_BLOCKS; dx <= SPAWN_VIEW_BLOCKS; dx += SPAWN_VIEW_STEP) {
					highest = Math.max(highest, world.uplift().heightAt(
							spawn.worldX() + dx, spawn.worldZ() + dz));
				}
			}

			System.out.printf("SPAWN seed %d at %.0f, %.0f: %,.0f blocks out, highest ground"
							+ " within %,d blocks %.0f%n",
					seed, spawn.worldX(), spawn.worldZ(), spawn.distance(),
					SPAWN_VIEW_BLOCKS, highest);
			printColumn(world, spawn.worldX(), spawn.worldZ());
		}, () -> System.out.printf("SPAWN seed %d: none within the search limit%n", seed));
	}

	private static void printColumn(
			final TerramaxWorld world, final double worldX, final double worldZ) {
		TerrainColumn column = world.terrain().columnAt(worldX, worldZ);
		TectonicHeight.Sample tectonic = column.uplift().tectonic();
		LooseGround loose = world.terrain().looseAt(worldX, worldZ);

		System.out.printf("COLUMN seed %d at %.0f, %.0f%n", world.seed(), worldX, worldZ);
		System.out.printf("  surface   %.3f%n", column.surface());
		System.out.printf("  water     %s%n",
				column.isDry() ? "none" : String.format("%.3f", column.waterLevel()));
		System.out.printf("  loose     %.1f blocks, %.0f%% of it rubble%n",
				loose.depth(), 100.0 * loose.rubble());
		GroundCover cover = world.terrain().coverAt(worldX, worldZ, column);
		System.out.printf("  cover     %s%n", cover.cover());
		System.out.printf("  frost     %s, %.1f blocks%n", cover.frost().kind(), cover.frost().depth());
		System.out.printf("  rock      %s%n",
				world.terrain().rocksAt(worldX, worldZ).apply(column.surface() - loose.depth()));
		System.out.printf("  type      %s%n", column.rangeType());
		System.out.printf("  uplift    %.3f = base %.1f, relief %.1f (plume %.1f, plateau %.1f),"
						+ " region %.1f (%s)%n",
				column.uplift().height(), tectonic.base(), tectonic.relief(),
				tectonic.hotspot(), tectonic.plateau(),
				column.uplift().height() - tectonic.height(),
				column.uplift().region().region().type());

		for (RangeType type : RangeType.values()) {
			if (column.margins().of(type) > 0.0) {
				System.out.printf("  margin    %-22s %.3f%n", type, column.margins().of(type));
			}
		}
	}

	/** The window every probe measures over unless told otherwise. */
	private static MapView continentalView(final TerrainModel model) {
		return new MapView(0, 0,
				model.plateSettings().crustSpacingBlocks() * CONTINENTAL_SPAN_CELLS, IMAGE_PIXELS);
	}

	private static void run(
			final String name, final TerrainModel model, final MapView view,
			final String... args) {
		ProbeRegistry.get(name).run(model, ProbeContext.over(view, args)).print();
	}

	/**
	 * Runs probes against one world, building it once.
	 *
	 * <p>One model for the whole list, because constructing it is the expensive part
	 * and the range suite is four probes over the same ground. Building one per probe
	 * would also mean the four described four separately constructed worlds, which are
	 * identical only as long as nothing in the pipeline is order dependent.
	 */
	private static void runProbes(
			final TerrainModel model, final List<String> names, final String[] args) {
		MapView view = continentalView(model);

		for (String name : names) {
			run(name, model, view, args);
		}
	}

	private static String[] tail(final String[] args, final int from) {
		return from >= args.length
				? new String[0]
				: java.util.Arrays.copyOfRange(args, from, args.length);
	}

	private static void listProbes() {
		System.out.println("PROBES, run with --probe <name> [args]");

		for (Probe probe : ProbeRegistry.all()) {
			System.out.printf("  %-15s %s%n", probe.name(), probe.description());
		}
	}

	/**
	 * The settings the range suite's numbers only mean anything against.
	 *
	 * <p>Half-widths and bin widths are all fractions of crust spacing, so a profile
	 * read without knowing the spacing it was measured at is a row of numbers with no
	 * units.
	 */
	private static void printRangeHeader(final TerrainModel model) {
		TerrainSettings terrain = model.terrainSettings();
		double spacing = model.plateSettings().crustSpacingBlocks();

		System.out.println("RANGE PROBE, tectonic relief before regions and rivers");
		System.out.printf("  crust spacing        %,.0f blocks%n", spacing);
		System.out.printf("  range half-width     %,.0f blocks (%.2f x spacing)%n",
				terrain.rangeWidthBlocks(spacing), terrain.rangeWidthFraction());
		System.out.printf("  blend width          %,.0f blocks%n", terrain.blendWidthBlocks(spacing));
		System.out.println();
	}

	private static void printConfiguration(final TerrainModel model) {
		var plates = model.plateSettings();
		var regions = model.regionSettings();

		System.out.println("Terramax terrain simulator");
		System.out.printf("  seed                %d%n", model.seed());
		System.out.printf("  crust spacing       %,.0f blocks%n", plates.crustSpacingBlocks());
		System.out.printf("  nuclei spacing      %,.0f blocks%n", plates.nucleiSpacingBlocks());
		System.out.printf("  nuclei max weight   %,.0f blocks (%.2fx spacing)%n",
				plates.nucleiMaxWeightBlocks(), plates.nucleiMaxWeightFactor());
		System.out.printf("  nuclei search       %dx%d cells%n",
				model.snapshot().plates().nuclei().searchRadiusCells() * 2 + 1,
				model.snapshot().plates().nuclei().searchRadiusCells() * 2 + 1);
		System.out.printf("  region spacing      %,.0f blocks%n", regions.spacingBlocks());
		System.out.printf("  continental target  %.0f%%%n", plates.continentalFraction() * 100.0);
		System.out.printf("  sea level           y=%d%n", plates.seaLevel());
		System.out.printf("  crust base          continent y=%d, ocean y=%d, +/- %d%n",
				plates.continentalBase(), plates.oceanicBase(), plates.baseVariation());
		System.out.println();
	}

	/**
	 * Reports what the terrain actually measures.
	 *
	 * <p>The point is to catch a mismatch between what the settings ask for and what
	 * the maths produces, which a picture will not reveal. Three defects in this
	 * project were invisible on the maps and immediately obvious here.
	 */
	private static void printStatistics(final TerrainStatistics s) {
		System.out.println();
		System.out.printf("Measured over %,d samples of the continental view:%n", s.samples());

		System.out.println();

		for (CrustType type : CrustType.values()) {
			System.out.printf("  %-12s %5.1f%% of area%n", type, s.crustShare(type) * 100.0);
		}

		System.out.println();
		System.out.printf("  %-12s %5.1f%% of area is plate interior%n",
				PlateBoundaryType.NONE, s.interiorShare() * 100.0);

		for (PlateBoundaryType type : PlateBoundaryType.values()) {
			if (type != PlateBoundaryType.NONE) {
				System.out.printf("  %-12s %5.1f%% of real boundaries%n",
						type, s.boundaryShare(type) * 100.0);
			}
		}

		System.out.println();
		System.out.printf("Plates in view: %d%n", s.plateCount());
		System.out.printf("  smallest        %,.0f blocks across%n", s.smallestPlateWidth());
		System.out.printf("  median          %,.0f blocks across%n", s.medianPlateWidth());
		System.out.printf("  largest         %,.0f blocks across%n", s.largestPlateWidth());
		System.out.printf("  ratio           %.1fx%n", s.plateSizeRatio());

		if (s.plateSizeIsFloored()) {
			System.out.printf("  (smallest is at the %,.0f-block sample spacing, so it and the"
					+ " ratio are grid artifacts)%n", s.sampleSpacing());
		}

		System.out.println();
		System.out.println("Regions by share of area:");

		for (RegionType type : RegionType.values()) {
			System.out.printf("  %-16s %5.1f%%%n", type, s.regionShare(type) * 100.0);
		}

		System.out.println();
		System.out.println("Elevation:");
		System.out.printf("  range           y=%,.0f to y=%,.0f%n", s.minHeight(), s.maxHeight());
		System.out.printf("  mean            y=%,.0f%n", s.meanHeight());
		System.out.printf("  above sea       %5.1f%%%n", s.aboveSeaShare() * 100.0);
		System.out.printf("  dimension       y=%d to y=%d, using %.0f%% of it%n",
				WorldBounds.MIN_Y, WorldBounds.MAX_Y,
				s.dimensionUsage(WorldBounds.MIN_Y, WorldBounds.MAX_Y) * 100.0);

		System.out.println();
		System.out.printf("Moisture, over %d samples:%n",
				TerrainStatistics.MOISTURE_GRID * TerrainStatistics.MOISTURE_GRID);
		System.out.printf("  rain            %.3f to %.3f, mean %.3f%n",
				s.minPrecipitation(), s.maxPrecipitation(), s.meanPrecipitation());
		System.out.printf("  humidity        %5.1f%%%n", s.meanHumidity() * 100.0);

		if (s.minHeight() < WorldBounds.MIN_Y || s.maxHeight() > WorldBounds.MAX_Y) {
			System.out.println();
			System.out.println("  *** OUT OF BOUNDS: terrain leaves the dimension and will be clipped");
		}
	}

	/**
	 * Finds the tallest terrain in the continental view and renders a close-up of it.
	 *
	 * <p>Most of the world is plate interior, so a view dropped at the origin usually
	 * contains no mountains at all and says nothing about whether the range machinery
	 * works. Hunting for one by panning is not a workflow. This goes and finds one.
	 *
	 * <p>Also prints a section straight across it, since a top-down view cannot show
	 * whether the ridges have valleys between them or are merely shaded to look as
	 * though they do.
	 */
	/**
	 * Times one moisture trajectory, the dearest thing in the generator.
	 *
	 * <p>Reported per node and per chunk, because those are wildly different numbers
	 * and only the second one decides whether this ships. A node is expensive; the
	 * lattice means a chunk pays a thousandth of one.
	 */
	/**
	 * Walks north from the equator printing the climate at each step.
	 *
	 * <p>Exists because a colour ramp cannot answer "is that edge real". A band
	 * boundary that looks like a hard step on the map is either a discontinuity in
	 * the model or a discontinuity in the palette, and only numbers separate the two.
	 */
	private static void printClimateTransect(final TerrainModel.Snapshot world) {
		var moisture = world.moisture().canonical();
		double step = TRANSECT_SPAN_BLOCKS / TRANSECT_STEPS;
		double equator = world.latitude().equatorZ();

		System.out.printf("%12s %6s %8s %8s %8s %8s %8s %8s%n",
				"z", "lat", "wind", "conv", "y", "rain", "rh", "foehn");

		for (int i = 0; i <= TRANSECT_STEPS; i++) {
			double worldZ = equator + i * step;
			double latitude = world.temperature().latitude(worldZ);
			var flow = world.wind().at(TRANSECT_X, worldZ, latitude);
			var air = moisture.solve(TRANSECT_X, worldZ);

			double separation = 12_000.0;
			double convergence = -(world.wind().baseFlow(
							worldZ + separation, world.temperature().latitude(worldZ + separation))
									.southward()
					- world.wind().baseFlow(
							worldZ - separation, world.temperature().latitude(worldZ - separation))
									.southward()) / (2.0 * separation);

			System.out.printf("%,12.0f %6.3f %8.3f %8.2e %8.0f %8.4f %7.0f%% %8.2f%n",
					worldZ, latitude, flow.speed(), convergence,
					world.coarse().heightAt(TRANSECT_X, worldZ),
					air.precipitation(), air.humidity() * 100.0, air.foehnWarming());
		}
	}

	private static void printMoistureCost(final TerrainModel.Snapshot world) {
		var moisture = world.moisture().canonical();
		double spacing = moisture.settings().latticeSpacingBlocks();

		// Off in a corner nothing else has touched, so the cache is cold and the
		// measurement is of the trace rather than of a hash lookup.
		double origin = 3_000_000.0;

		for (int i = 0; i < MOISTURE_WARMUP_NODES; i++) {
			moisture.solve(origin + i * spacing, origin);
		}

		long start = System.nanoTime();

		for (int i = 0; i < MOISTURE_BENCH_NODES; i++) {
			moisture.solve(origin - i * spacing, origin + spacing);
		}

		double perNodeMs = (System.nanoTime() - start) / 1e6 / MOISTURE_BENCH_NODES;

		// A 16 by 16 chunk against a lattice cell, times the four nodes a bilinear
		// read touches. Nodes are shared with neighbouring chunks, so this is an
		// upper bound rather than an average.
		double nodesPerChunk = 4.0 * (16.0 * 16.0) / (spacing * spacing);

		System.out.println();
		System.out.println("MOISTURE COST");
		System.out.printf("  fetch traced                 %,10.0f blocks upwind%n",
				moisture.settings().fetchBlocks());
		System.out.printf("  one node                     %10.2f ms%n", perNodeMs);
		System.out.printf("  amortised per chunk          %10.4f ms%n",
				perNodeMs * nodesPerChunk);
	}

	private static void writeRangeDetail(
			final TerrainModel.Snapshot world, final double spacing) throws IOException {
		double span = spacing * CONTINENTAL_SPAN_CELLS;
		double step = span / RANGE_SEARCH_GRID;
		double origin = -span * 0.5;

		double bestX = 0.0;
		double bestZ = 0.0;
		double best = -Double.MAX_VALUE;

		for (int iz = 0; iz < RANGE_SEARCH_GRID; iz++) {
			for (int ix = 0; ix < RANGE_SEARCH_GRID; ix++) {
				double worldX = origin + ix * step;
				double worldZ = origin + iz * step;
				double height = world.coarse().heightAt(worldX, worldZ);

				if (height > best) {
					best = height;
					bestX = worldX;
					bestZ = worldZ;
				}
			}
		}

		MapView view = new MapView(bestX, bestZ, spacing * RANGE_SPAN_CELLS, IMAGE_PIXELS);

		System.out.println();
		System.out.printf("Tallest terrain found at %,.0f, %,.0f at y=%,.0f%n", bestX, bestZ, best);

		writeTerrain("range-raw", view, world, MapRenderer.TerrainLayer.ELEVATION_RAW);
		writeTerrain("range-elevation", view, world,
				MapRenderer.TerrainLayer.ELEVATION_HYPSOMETRIC);

		// Wind at range scale is the only view where deflection is legible. The whole
		// view sits inside one climate band, so the base flow is near-constant and
		// every variation on screen is terrain bending the air.
		writeTerrain("range-incision", view, world, MapRenderer.TerrainLayer.INCISION);
		writeTerrain("range-drainage", view, world, MapRenderer.TerrainLayer.DRAINAGE);
		writeTerrain("range-wind", view, world, MapRenderer.TerrainLayer.WIND);
		writeTerrain("range-life-zone", view, world, MapRenderer.TerrainLayer.LIFE_ZONE);

		// Rain shadow is only visible where one range fills the frame. At continental
		// scale a range is four pixels wide and its lee is one.
		writeTerrain("range-precipitation", view, world,
				MapRenderer.TerrainLayer.PRECIPITATION);
		writeTerrain("range-foehn", view, world, MapRenderer.TerrainLayer.FOEHN_WARMING);

		double reach = spacing * RANGE_SPAN_CELLS * 0.5;
		var section = CrossSectionPlotter.plot(
				world.terrainFor(2.0 * reach / CROSS_SECTION_WIDTH),
				bestX - reach, bestZ - reach * 0.3,
				bestX + reach, bestZ + reach * 0.3,
				WorldBounds.MIN_Y, WorldBounds.MAX_Y, WorldBounds.SEA_LEVEL,
				CROSS_SECTION_WIDTH, CROSS_SECTION_HEIGHT);

		ImageIO.write(section, "PNG", OUTPUT_DIR.resolve("range-section.png").toFile());
		System.out.printf("  %-30s %,10.0f blocks along%n", "range-section", reach * 2.0);
	}

	/**
	 * Plots a profile across several plates.
	 *
	 * <p>Runs diagonally rather than along an axis, so it cuts boundaries at varied
	 * angles instead of repeatedly hitting them square on.
	 */
	private static void writeCrossSection(
			final TerrainModel.Snapshot world, final double spacing) throws IOException {
		double reach = spacing * CROSS_SECTION_CELLS * 0.5;

		long start = System.nanoTime();
		var image = CrossSectionPlotter.plot(
				world.terrainFor(2.0 * reach / CROSS_SECTION_WIDTH),
				-reach, -reach * 0.4,
				reach, reach * 0.4,
				WorldBounds.MIN_Y, WorldBounds.MAX_Y, WorldBounds.SEA_LEVEL,
				CROSS_SECTION_WIDTH, CROSS_SECTION_HEIGHT);
		long elapsedMs = (System.nanoTime() - start) / 1_000_000L;

		ImageIO.write(image, "PNG", OUTPUT_DIR.resolve("cross-section.png").toFile());

		System.out.printf("  %-30s %,10.0f blocks along,                        %5d ms%n",
				"cross-section", reach * 2.0 * Math.hypot(1.0, 0.4), elapsedMs);
	}

	private static void writePlates(
			final String name, final MapView view,
			final TerrainModel.Snapshot world, final MapRenderer.Layer layer) throws IOException {
		write(name, view, MapRenderer.render(world.plates(), view, layer));
	}

	private static void writeTerrain(
			final String name, final MapView view,
			final TerrainModel.Snapshot world,
			final MapRenderer.TerrainLayer layer) throws IOException {
		write(name, view, MapRenderer.renderTerrain(
				world, view, layer, WorldBounds.MIN_Y, WorldBounds.MAX_Y, WorldBounds.SEA_LEVEL));
	}

	/**
	 * Renders one named place, from coordinates a probe printed.
	 *
	 * <p>The probes report where their worst case is, and until now there was no way
	 * to go and look at it: every render in this file is centred on the origin at a
	 * fixed span. A number that names a location is only half an answer, and this is
	 * the other half.
	 *
	 * <p>Writes a grayscale plan view and a west-to-east section through the same
	 * point, because the two fail differently. A step in the surface is unmistakable
	 * in section and can hide in plan view as an ordinary edge; an artefact with a
	 * shape, a lattice line or a rectangle, is obvious in plan view and invisible in
	 * any one section.
	 */
	private static void inspect(
			final TerrainModel.Snapshot world,
			final double worldX, final double worldZ, final double spanBlocks,
			final String name) throws IOException {
		Files.createDirectories(OUTPUT_DIR);

		MapView view = new MapView(worldX, worldZ, spanBlocks, IMAGE_PIXELS);

		System.out.printf("INSPECT %s at %,.0f, %,.0f across %,.0f blocks%n",
				name, worldX, worldZ, spanBlocks);

		writeTerrain(name + "-raw", view, world, MapRenderer.TerrainLayer.ELEVATION_RAW);
		writeTerrain(name + "-hypsometric", view, world,
				MapRenderer.TerrainLayer.ELEVATION_HYPSOMETRIC);

		write(name + "-section", view, CrossSectionPlotter.plot(
				world.terrainFor(view.blocksPerPixel()),
				worldX - spanBlocks * 0.5, worldZ,
				worldX + spanBlocks * 0.5, worldZ,
				WorldBounds.MIN_Y, WorldBounds.MAX_Y, WorldBounds.SEA_LEVEL,
				CROSS_SECTION_WIDTH, CROSS_SECTION_HEIGHT));

		printSteps(world.uplift().tectonic(), worldX, worldZ, spanBlocks);
	}

	/**
	 * The biggest one-block steps along the inspected section, and what changed at each.
	 *
	 * <p>A section image proves a wall is there and says nothing about why. This walks
	 * the same line and reports, for the worst steps, which side of the boundary the
	 * query landed on and what that made the margin classify as, which is the
	 * difference between a steep slope and a discontinuity.
	 */
	private static void printSteps(
			final TectonicHeight tectonic,
			final double worldX, final double worldZ, final double spanBlocks) {
		double startX = worldX - spanBlocks * 0.5;
		int steps = (int) spanBlocks;

		record Step(double x, double jump, String before, String after) {
		}

		var worst = new java.util.ArrayList<Step>();
		TectonicHeight.Sample previous = tectonic.sample(startX, worldZ);

		for (int i = 1; i < steps; i++) {
			double x = startX + i;
			TectonicHeight.Sample current = tectonic.sample(x, worldZ);
			double jump = Math.abs(current.height() - previous.height());

			if (jump >= STEP_REPORT_BLOCKS) {
				worst.add(new Step(x, jump, describe(previous), describe(current)));
			}

			previous = current;
		}

		System.out.printf("  one-block steps of %,.0f blocks or more: %d%n",
				STEP_REPORT_BLOCKS, worst.size());

		worst.stream()
				.sorted((a, b) -> Double.compare(b.jump(), a.jump()))
				.limit(STEP_REPORT_LIMIT)
				.forEach(step -> System.out.printf("    x=%,10.0f  %7.1f blocks   %s   ->   %s%n",
						step.x(), step.jump(), step.before(), step.after()));
	}

	/**
	 * Own crust type and margin class, the two things a step is usually blamed on,
	 * plus how much of the relief came from a plume.
	 *
	 * <p>The plume share is here because a step's class can hold across it while the
	 * cause changes completely. Hotspot relief is added to whatever the nearest margin
	 * builds, so a chain of shields crossing a quiet transform margin reports as
	 * transform on both sides of a 36-block jump, and without this column there is
	 * nothing in the line to say which of the two built it.
	 */
	private static String describe(final TectonicHeight.Sample sample) {
		return String.format("%-11s %-21s base %5.0f rel %6.0f plume %6.0f",
				sample.plate().crust().crustType(), Probes.marginClass(sample),
				sample.base(), sample.relief(), sample.hotspot());
	}

	private static void write(
			final String name, final MapView view,
			final java.awt.image.BufferedImage image) throws IOException {
		ImageIO.write(image, "PNG", OUTPUT_DIR.resolve(name + ".png").toFile());

		System.out.printf("  %-30s %,10.0f blocks across, %,8.2f blocks/pixel%n",
				name, view.spanBlocks(), view.blocksPerPixel());
	}
}
