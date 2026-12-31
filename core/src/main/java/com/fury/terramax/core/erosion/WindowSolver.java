// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.climate.WindField;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.geology.RockHistory;
import com.fury.terramax.core.terrain.UpliftHeight;
import com.fury.terramax.core.util.SharedTiles;
import com.fury.terramax.core.watch.LandStep;
import com.fury.terramax.core.watch.LandWatch;
import com.fury.terramax.core.watch.Making;
import com.fury.terramax.core.watch.Relief;
import java.util.Optional;
import java.util.function.DoubleConsumer;
import java.util.stream.IntStream;

/**
 * Erodes one square of the world.
 *
 * <p>A coarse grid reaching far past the square finds where the large valleys run. Finer
 * grids over the square itself then start from the grid before, each at half its cell. On the
 * last of them rock breaks up, and the loose part slides and settles.
 *
 * <p>The result depends on the square's centre and the world alone, never on which windows
 * were solved before it or on how many threads there are.
 */
public final class WindowSolver {
	/** Height of the sea, where cutting stops but in closed basins below it. */
	static final double SHORE = 0.0;

	/** Shares of the time for a window's surroundings after which each of their parts is there. */
	private static final double RIVERS_SHAPED = 0.1;
	private static final double UPLIFT_READ = 0.13;
	private static final double STYLES_READ = 0.18;

	/** Blocks between the heights shown to a watcher. */
	static final double SHOWN_CELL = 8.0;

	/** Blocks between the nodes rivers are looked up at for the finished ground. */
	private static final double RIVER_CELL = 16.0;

	/** Finer than this the uplift has no shape of its own, nor does the way ground wears. */
	private static final double UPLIFT_CELL = 32.0;
	private static final double UPLIFT_BORDER = 128.0;

	/** Uplift at which a range's own gain has fully replaced the lowland gain. */
	private static final double FULL_GAIN_UPLIFT = 1_100.0;

	/** Least share of its uplift that uneven raising leaves a place. */
	private static final double MIN_ROUGH = 0.2;

	/** Unevenness of the ground before the first step, which gives water somewhere to run. */
	private static final double START_ROUGHNESS = 5.0;
	private static final double START_MIN_HEIGHT = 1.0;

	/** Below this the rounding is too weak to see. */
	private static final double LEAST_CREEP = 0.01;

	/** A river holds every node this many cells from it, so that its nodes always join up. */
	private static final double RIVER_CELLS = 0.75;

	private final long seed;
	private final UpliftHeight uplift;
	private final DrainageMap drainage;
	private final TemperatureField temperature;
	private final ErosionSettings settings;
	private final ErosionNoise noise;
	private final LandWatch watch;
	private final RockHistory history;
	private final RockField rocks;
	private final PrevailingWind wind;
	private final CoverField covers;
	private final Lookups forWindows;
	private final Lookups forRough;

	/**
	 * @param rain  on a lattice fine enough to tell the two sides of a range apart
	 * @param watch told how far each window is
	 */
	public WindowSolver(
			final long seed, final UpliftHeight uplift, final DrainageMap drainage,
			final MoistureField rain, final TemperatureField temperature,
			final WindField wind, final ErosionSettings settings, final LandWatch watch) {
		this.watch = watch;
		this.seed = seed;
		this.uplift = uplift;
		this.drainage = drainage;
		this.temperature = temperature;
		this.settings = settings;
		this.noise = ErosionNoise.create(seed, settings.texture());
		StyleField styles = new StyleField(uplift, rain, temperature, noise);
		this.history = new RockHistory(seed);
		this.rocks = new RockField(history, styles, uplift, UPLIFT_CELL);
		this.wind = new PrevailingWind(wind, temperature);
		this.covers = new CoverField(seed, rocks, temperature, this.wind);
		this.forWindows = lookups(styles, UPLIFT_CELL, RIVER_CELL);
		this.forRough = lookups(styles, settings.coarse().cell(), settings.coarse().cell());
	}

	/** The rocks that shape this ground. */
	public RockField rocks() {
		return rocks;
	}

	/** What covers this ground. */
	public CoverField covers() {
		return covers;
	}

	/** What windows of one kind look up, shared between them. */
	private record Lookups(
			double upliftCell, double riverCell, SharedTiles<double[]> uplift,
			SharedTiles<GroundStyle[]> styles, SharedTiles<RiverGrid.RiverTile> rivers) {
	}

	private Lookups lookups(
			final StyleField styles, final double upliftCell, final double riverCell) {
		return new Lookups(upliftCell, riverCell, upliftTiles(upliftCell),
				StyleGrid.tiles(styles, upliftCell),
				RiverGrid.tiles(drainage, riverCell));
	}

	private SharedTiles<double[]> upliftTiles(final double cell) {
		return WindowTiles.of(cell, (firstX, firstZ, side) -> {
			ErosionGrid tile = new ErosionGrid(seed, cell, side, firstX, firstZ);

			for (int c = 0; c < tile.nodes(); c++) {
				tile.heights[c] = uplift.heightAt(tile.x[c], tile.z[c]);
			}

			return tile.heights;
		});
	}

	/** Everything a window's grids read while they are being set up. */
	private record Surroundings(ErosionGrid uplift, StyleGrid styles, RiverGrid rivers) {
	}

	/**
	 * Solves the window around a centre. Takes seconds, on this thread and its pool, or the
	 * common pool if it has none.
	 */
	public ErodedWindow solve(final double centreX, final double centreZ) {
		ErosionSettings.Window window = settings.window();
		double usable = window.spacing();
		double fineHalf = usable + window.fineMargin();
		Optional<Making> making = watch.of(centreX, centreZ);
		making.ifPresent(notes -> notes.reach(LandStep.RIVERS, 0.0));
		Surroundings around = surroundings(
				forWindows, centreX, centreZ, fineHalf + window.wideMargin(),
				done -> making.ifPresent(notes -> notes.reach(LandStep.RIVERS, done)));
		ErosionSettings.Stage fine = settings.fine();
		Eroded eroded = erodeCoarsely(around, centreX, centreZ, fineHalf + window.wideMargin(),
				telling(making, LandStep.VALLEYS, 0.0, 1.0));
		double worn = 0.0;

		for (double cell = settings.coarse().cell() / 2.0; cell >= fine.cell(); cell /= 2.0) {
			double share = shareOfWear(cell, fine.cell());
			eroded = erode(around, eroded.grid(),
					new ErosionGrid(seed, cell, centreX, centreZ, fineHalf), fine,
					telling(making, LandStep.WEAR, worn, share));
			worn += share;
		}

		ErosionGrid grid = eroded.grid();
		DebrisStage debris = new DebrisStage(grid, eroded.ground(), settings.debris());
		Telling settling = telling(making, LandStep.LOOSE_ROCK, 0.0, 1.0);
		debris.run(climate(around, grid),
				step -> settling.stands(grid, (double) step / settings.debris().steps()));

		return new ErodedWindow(
				KeptHeights.of(grid, seed, centreX, centreZ, usable),
				KeptDebris.of(grid, debris, seed, centreX, centreZ, usable),
				ExposureGrid.of(grid, around.rivers()::isKeptFromSea, wind, centreX, centreZ, fineHalf, usable),
				around.rivers().lakes().crop(centreX, centreZ, usable));
	}

	/** Tells a watcher how a grid stands, and what share of its steps are done. */
	@FunctionalInterface
	private interface Telling {
		Telling NOBODY = (grid, done) -> { };

		void stands(ErosionGrid grid, double done);
	}

	/**
	 * @param from  share of the step done before this grid
	 * @param share what this grid adds to it
	 */
	private Telling telling(
			final Optional<Making> making, final LandStep step, final double from, final double share) {
		return making.<Telling>map(notes -> (grid, done) -> {
			notes.reach(step, from + share * done);
			notes.show(() -> Relief.of((x, z) -> SummitEasing.ease(grid.heightAt(x, z)),
					notes.centre().x(), notes.centre().z(), settings.window().spacing(), SHOWN_CELL));
		}).orElse(Telling.NOBODY);
	}

	/** Share of the time for all finer grids that the one of this cell takes: each has four times the nodes. */
	private double shareOfWear(final double cell, final double finest) {
		double all = 0.0;

		for (double each = settings.coarse().cell() / 2.0; each >= finest; each /= 2.0) {
			all += 1.0 / (each * each);
		}

		return 1.0 / (cell * cell * all);
	}

	/**
	 * Solves a much larger window by the first stage alone.
	 *
	 * <p>It shows where the land, the ranges and the large valleys are, to within tens of
	 * blocks of height.
	 */
	public ErodedWindow solveRoughly(final double centreX, final double centreZ) {
		ErosionSettings.Window window = settings.rough();
		double wideHalf = window.spacing() + window.fineMargin() + window.wideMargin();
		Surroundings around = surroundings(
				forRough, centreX, centreZ, wideHalf, done -> { });

		return new ErodedWindow(
				KeptHeights.of(erodeCoarsely(around, centreX, centreZ, wideHalf, Telling.NOBODY).grid(),
						seed, centreX, centreZ, window.spacing()),
				null, null,
				around.rivers().lakes().crop(centreX, centreZ, window.spacing()));
	}

	/** @param progress told what share is done, now and then */
	private Surroundings surroundings(
			final Lookups shared,
			final double centreX, final double centreZ, final double half, final DoubleConsumer progress) {
		drainage.prepare(centreX, centreZ, half);
		progress.accept(RIVERS_SHAPED);
		ErosionGrid raised = upliftGrid(shared, centreX, centreZ, half + UPLIFT_BORDER);
		progress.accept(UPLIFT_READ);
		StyleGrid styles = new StyleGrid(shared.styles(), shared.upliftCell(), centreX, centreZ, half);
		progress.accept(STYLES_READ);

		return new Surroundings(raised, styles, new RiverGrid(drainage, shared.rivers(), raised, noise.rough(),
				shared.riverCell(), centreX, centreZ, half));
	}

	private DebrisStage.Climate climate(final Surroundings around, final ErosionGrid grid) {
		return c -> {
			GroundStyle style = around.styles().at(grid.x[c], grid.z[c]);

			return new DebrisStage.Weather(
					style.seaTemperature() - temperature.cooling(grid.heights[c]), style.rain());
		};
	}

	/** A grid worn into shape, and what its nodes are made of. */
	private record Eroded(ErosionGrid grid, Ground ground) {
	}

	private Eroded erodeCoarsely(
			final Surroundings around,
			final double centreX, final double centreZ, final double half, final Telling telling) {
		ErosionSettings.Stage coarse = settings.coarse();

		return erode(around, null,
				new ErosionGrid(seed, coarse.cell(), centreX, centreZ, half), coarse, telling);
	}

	private ErosionGrid upliftGrid(
			final Lookups shared, final double centreX, final double centreZ, final double half) {
		ErosionGrid grid = new ErosionGrid(seed, shared.upliftCell(), centreX, centreZ, half);
		shared.uplift().read(grid.firstX, grid.firstZ, grid.size,
				(tile, from, to) -> grid.heights[to] = tile[from]);

		return grid;
	}

	/** @param before the grid to start from, or null for the first */
	private Eroded erode(
			final Surroundings around, final ErosionGrid before,
			final ErosionGrid grid, final ErosionSettings.Stage stage, final Telling telling) {
		Ground ground = new Ground(grid.nodes(), history);
		IntStream.range(0, grid.nodes()).parallel().forEach(c ->
				setUp(around, before, grid, ground, c));
		new StreamPowerSolver(grid, ground).run(stage.steps(), stage.dt(),
				step -> telling.stands(grid, (double) step / stage.steps()));

		return new Eroded(grid, ground);
	}

	private void setUp(
			final Surroundings around, final ErosionGrid before,
			final ErosionGrid grid, final Ground ground, final int c) {
		double x = grid.x[c];
		double z = grid.z[c];
		double budget = around.uplift().heightAt(x, z);
		double floor = around.rivers().floorAt(x, z);
		double shore = around.rivers().shoreAt(x, z);
		double base = Math.min(budget, Math.max(shore, floor));
		double rough = noise.rough().sample(x, z);
		RiverGrid.Beside beside = around.rivers().beside(x, z);
		double river = beside.heldAt(RIVER_CELLS * grid.cell, budget);
		double cut = beside.cutAt(RIVER_CELLS * grid.cell);
		int i = c % grid.size;
		int j = c / grid.size;
		double lakeFloor = beside.lakeFloor();
		boolean edge = i == 0 || j == 0 || i == grid.size - 1 || j == grid.size - 1;

		if (around.rivers().lakes().covers(x, z, budget)) {
			ground.outlet[c] = true;
			grid.heights[c] = lakeFloor;
		} else if (!Double.isNaN(river)) {
			ground.outlet[c] = true;
			grid.heights[c] = river > SHORE || around.rivers().isCutOff(x, z)
					? river : Math.min(budget, SHORE);
		} else if (edge) {
			ground.outlet[c] = true;
			grid.heights[c] = before == null ? base : before.heightAt(x, z);
		} else if (budget <= shore && lakeFloor <= Math.max(budget, shore)
				|| around.rivers().isLevelled(budget, x, z)) {
			ground.outlet[c] = true;
			grid.heights[c] = Math.max(lakeFloor, budget);
		} else {
			// What the grid before held for the river, this one frees again.
			double bank = before == null ? Double.NaN
					: beside.heldAt(RIVER_CELLS * before.cell, budget);
			double start = before == null
					? Math.max(shore + START_MIN_HEIGHT, budget + START_ROUGHNESS * rough)
					: before.heightAt(x, z);
			grid.heights[c] = Math.max(lakeFloor,
					Double.isNaN(bank) ? start : Math.max(start, bank));
		}

		GroundStyle style = around.styles().at(x, z);
		// A river leaves a lake through a gap in its rim.
		ground.floor[c] = Double.isNaN(river) ? Math.max(lakeFloor, Math.min(base, cut))
				: grid.heights[c];
		ground.ceiling[c] = cut;
		describe(ground, c, x, z, budget, base, rough, style);
	}

	/** How this node rises, wears and stands, from its style and its rock. */
	private void describe(
			final Ground ground, final int c, final double x, final double z,
			final double budget, final double base, final double rough, final GroundStyle style) {
		RangeStyle range = style.range();
		double gain = lerp(settings.lowlandGain(), range.gain(),
				smoothstep(budget / FULL_GAIN_UPLIFT));

		ground.raise[c] = range.wear() * (budget - base) * gain
				* Math.max(MIN_ROUGH, 1.0 + settings.texture().roughness() * 2.0 * rough);
		ground.carried[c] = budget * range.support()
				* (1.0 + settings.texture().roughness() * rough);
		ground.streamPower[c] = range.wear() * range.streamPower();
		ground.hold[c] = style.hold()
				* Math.exp(range.grain() * 2.0 * noise.grain().sample(x, z));
		ground.headArea[c] = range.headWidth() * range.headWidth();
		ground.creep[c] = ground.outlet[c] || range.creep() < LEAST_CREEP ? 0.0 : range.creep();
		ground.rocks.set(c, history.columnAt(x, z, style.events(budget)));
	}
}
