// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.fluvial.RiversBeside;
import com.fury.terramax.core.fluvial.StreamMap;
import com.fury.terramax.core.fluvial.WornGround;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SolvedStore;
import com.fury.terramax.core.util.Waiting;
import com.fury.terramax.core.watch.LandWatch;
import com.fury.terramax.core.watch.Relief;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import java.util.stream.Stream;

/**
 * The eroded surface of the whole world, solved in overlapping windows.
 *
 * <p>Up to four windows cover a column. Each counts fully at its centre and not at all where
 * its usable square ends, so no window's edge shows. Which windows count, and for how much,
 * follows from the position alone, so the height never depends on what was asked before.
 *
 * <p>The first column in a new area waits for its windows, unless
 * {@link #prepareFor} had them solved in time or a {@link SolvedStore} still has them. Later
 * ones only read them.
 */
public final class ErodedGround implements HeightField {
	/** One in this many kept windows may be an early one, so that they never crowd out the rest. */
	private static final int KEPT_PER_EARLY = 2;

	/** Blocks beside a river that keep a higher lake out of it. */
	private static final double LAKE_BANK = 8.0;

	/** Blocks over the lowest that sediment allows within which it is what the ground is made of. */
	private static final double HELD_CLOSE = 0.5;

	/** Least depth of a lake, enough to fill a block. */
	private static final double LEAST_LAKE_DEPTH = 1.0;

	/** Blocks past the end of a lake's reach where its water still has to be held. */
	private static final double LAKE_EDGE = 2.0;

	private final Solve solve;
	private final DrainageMap drainage;

	private final LandWatch watch;

	/** Null on rough ground, whose rivers stay as planned. */
	private StreamMap streams;
	private final double spacing;
	private final int earlyLimit;

	/** Most recently used last. Guarded by itself. */
	private final Map<Long, CompletableFuture<ErodedWindow>> windows;

	/** Windows to solve early, soonest needed first. Guarded by {@link #windows}. */
	private List<WindowForecast.Wanted> early = List.of();

	private final SolveQueue.EarlySource earlySource = this::nextEarly;

	private volatile SolvedStore<ErodedWindow> store = SolvedStore.none();

	/** Whether the world has been closed. */
	private volatile boolean left;

	/** Solves the window around a centre. */
	@FunctionalInterface
	public interface Solve {
		ErodedWindow window(double centreX, double centreZ);
	}

	/** The ground as it has worn, which small streams and steep rivers are laid into. */
	private final class Worn implements WornGround {
		@Override
		public double heightAt(final double worldX, final double worldZ) {
			Fade fade = fadeAt(worldX, worldZ);

			return fade.blend(windowsOf(fade), window -> window.heightAt(worldX, worldZ));
		}

		@Override
		public void await(final double west, final double north, final double east, final double south) {
			// All are asked for before any is waited for, so they are solved side by side.
			windowsWithin(west, north, east, south).map(place -> window(place[0], place[1])).toList()
					.forEach(Waiting::on);
		}
	}

	/** Numbers of the windows that the columns of a rectangle need. */
	private Stream<long[]> windowsWithin(
			final double west, final double north, final double east, final double south) {
		long lastX = (long) Math.floor(east / spacing) + 1;
		long lastZ = (long) Math.floor(south / spacing) + 1;

		return LongStream.rangeClosed((long) Math.floor(north / spacing), lastZ).boxed()
				.flatMap(z -> LongStream.rangeClosed((long) Math.floor(west / spacing), lastX)
						.mapToObj(x -> new long[] {x, z}));
	}

	/** Ground with its rivers as planned, too coarse to look for streams on. */
	public static ErodedGround rough(
			final Solve solve, final DrainageMap drainage, final ErosionSettings.Window settings) {
		// Nobody opens this watch: rough ground only serves searches.
		return new ErodedGround(solve, drainage, settings, new LandWatch());
	}

	/**
	 * Ground with its rivers and streams laid into it.
	 *
	 * @param watch told which windows somebody waits for, and when they are there
	 */
	public static ErodedGround fine(
			final long seed, final Solve solve, final DrainageMap drainage, final ErosionSettings.Window settings,
			final LandWatch watch) {
		ErodedGround ground = new ErodedGround(solve, drainage, settings, watch);
		ground.streams = new StreamMap(seed, drainage, ground.new Worn(), watch);

		return ground;
	}

	/** @param drainage the rivers that cut their beds into the solved ground */
	private ErodedGround(
			final Solve solve, final DrainageMap drainage, final ErosionSettings.Window settings,
			final LandWatch watch) {
		this.watch = watch;
		this.solve = solve;
		this.drainage = drainage;
		this.spacing = settings.spacing();
		this.earlyLimit = settings.cacheLimit() / KEPT_PER_EARLY;
		this.windows = new LinkedHashMap<>(16, 0.75f, true) {
			private static final long serialVersionUID = 1L;

			@Override
			protected boolean removeEldestEntry(
					final Map.Entry<Long, CompletableFuture<ErodedWindow>> eldest) {
				return size() > settings.cacheLimit();
			}
		};
	}

	/** The rivers and streams that lie in this ground beside a column. Solves what it needs. */
	public RiversBeside riversBeside(final double worldX, final double worldZ) {
		return streams == null ? drainage.riversBeside(worldX, worldZ) : streams.riversBeside(worldX, worldZ);
	}

	@Override
	public double heightAt(final double worldX, final double worldZ) {
		Fade fade = fadeAt(worldX, worldZ);

		return finished(fade, windowsOf(fade), worldX, worldZ);
	}

	/**
	 * The solved ground with its rivers and lakes. A lake is deep enough to fill a block right up to
	 * its shore, or level land hardly under its water would lie bare.
	 */
	private double finished(
			final Fade fade, final List<CompletableFuture<ErodedWindow>> solved,
			final double worldX, final double worldZ) {
		double height = withRivers(fade, solved, worldX, worldZ);
		double lake = drainage.lakeSurfaceAt(worldX, worldZ);

		return height < lake ? Math.min(height, lake - LEAST_LAKE_DEPTH) : height;
	}

	/**
	 * The solved ground with its river beds and banks.
	 *
	 * <p>They are cut here rather than in the windows, whose nodes are as far apart as a small
	 * river is wide. The windows hold the ground along a river at its water level.
	 */
	private double withRivers(
			final Fade fade, final List<CompletableFuture<ErodedWindow>> solved,
			final double worldX, final double worldZ) {
		double height = fade.blend(solved, window -> window.heightAt(worldX, worldZ));
		RiversBeside rivers = riversBeside(worldX, worldZ);

		if (rivers == RiversBeside.NONE) {
			return holdingLake(worldX, worldZ, height);
		}

		boolean cutOff = drainage.isCutOff(worldX, worldZ);
		double lowered = cutOff ? height : rivers.withDrownedValleys(worldX, worldZ, height);

		if (lowered < height) {
			lowered = Math.min(height, Math.max(lowered,
					fade.blend(solved, window -> window.lakeFloorAt(worldX, worldZ))));
		}

		RiverSample river = rivers.at(worldX, worldZ);

		if (river.onWater()) {
			return Math.min(lowered, river.bed());
		}

		// The shore of a lake stays as high as its water.
		lowered = Math.min(lowered, Math.max(river.side(), drainage.lakeSurfaceAt(worldX, worldZ)));

		// The banks of a river that meets a lake at its level would shut it off from the water.
		if (lowered < river.level() && river.level() == drainage.lakeSurfaceAt(worldX, worldZ)) {
			return lowered;
		}

		// Where a river has just left a lake it runs lower, still within the lake's reach.
		double lake = river.edge() < LAKE_BANK && (river.level() > WindowSolver.SHORE || cutOff)
				? highestLakeBeside(worldX, worldZ) : DrainageSample.NO_LAKE;

		return Math.max(lowered, Math.max(river.bank(),
				lake > river.level() ? lake : holdingLake(worldX, worldZ, RiverSample.NO_BANK)));
	}

	/** Lifts the ground right past the end of a lake's reach to the water, or it would stand there as a wall. */
	private double holdingLake(final double worldX, final double worldZ, final double height) {
		double lake = highestLakeBeside(worldX, worldZ);

		// A lake at the level of the sea needs no hold where the sea stands around it.
		boolean holds = lake > WindowSolver.SHORE || drainage.isCutOff(worldX, worldZ);

		return holds && lake > height && drainage.lakeSurfaceAt(worldX, worldZ) == DrainageSample.NO_LAKE
				? lake : height;
	}

	private double highestLakeBeside(final double worldX, final double worldZ) {
		return Math.max(
				Math.max(drainage.lakeSurfaceAt(worldX - LAKE_EDGE, worldZ - LAKE_EDGE),
						drainage.lakeSurfaceAt(worldX + LAKE_EDGE, worldZ - LAKE_EDGE)),
				Math.max(drainage.lakeSurfaceAt(worldX - LAKE_EDGE, worldZ + LAKE_EDGE),
						drainage.lakeSurfaceAt(worldX + LAKE_EDGE, worldZ + LAKE_EDGE)));
	}

	/** Whether sediment or the rim of a lake holds the ground up here, rather than its own rock. */
	boolean isHeldUp(final double worldX, final double worldZ, final double surface) {
		Fade fade = fadeAt(worldX, worldZ);

		return surface < HELD_CLOSE + fade.blend(windowsOf(fade), window -> window.lakeFloorAt(worldX, worldZ));
	}

	/** Looks for windows here before solving them, and leaves every solved one here. */
	public void keepIn(final SolvedStore<ErodedWindow> windowStore) {
		store = windowStore;
	}

	/** The loose ground lying on the rock here. Solves what it needs, as {@link #heightAt} does. */
	public LooseGround looseAt(final double worldX, final double worldZ) {
		Fade fade = fadeAt(worldX, worldZ);
		List<CompletableFuture<ErodedWindow>> solved = windowsOf(fade);

		return new LooseGround(
				fade.blend(solved, window -> window.looseAt(worldX, worldZ).depth()),
				fade.blend(solved, window -> window.looseAt(worldX, worldZ).rubble()));
	}

	/** Blocks to the sea, at most {@link ExposureGrid#FAR_INLAND}. Solves what it needs. */
	public double inlandAt(final double worldX, final double worldZ) {
		return exposureAt(worldX, worldZ).inland();
	}

	/** How open the place lies to waves and wind. Solves what it needs. */
	Exposure exposureAt(final double worldX, final double worldZ) {
		Fade fade = fadeAt(worldX, worldZ);
		List<CompletableFuture<ErodedWindow>> solved = windowsOf(fade);

		return new Exposure(
				fade.blend(solved, window -> window.exposureAt(worldX, worldZ).waves()),
				fade.blend(solved, window -> window.exposureAt(worldX, worldZ).inland()),
				fade.blend(solved, window -> window.exposureAt(worldX, worldZ).rise()),
				fade.blend(solved, window -> window.exposureAt(worldX, worldZ).lee()));
	}

	/**
	 * Gets the ground ready where these travellers are heading, in place of what was asked for
	 * this way before. Never waits. An empty collection calls it off.
	 */
	public void prepareFor(final Collection<Traveller> travellers) {
		List<WindowForecast.Wanted> wanted = WindowForecast.of(travellers, spacing, earlyLimit);

		synchronized (windows) {
			early = wanted;

			// Reading a window marks it as used, which keeps the ones travellers are near.
			for (WindowForecast.Wanted window : wanted) {
				windows.get(key(window.place().indexX(), window.place().indexZ()));
			}
		}

		SolveQueue.SHARED.offerEarly(earlySource);
	}

	/** The world is being closed. What is still to be solved of it waits for every world that is open. */
	public void leave() {
		prepareFor(List.of());
		left = true;
	}

	private Optional<SolveQueue.EarlySolve> nextEarly() {
		synchronized (windows) {
			for (WindowForecast.Wanted window : early) {
				WindowForecast.Place place = window.place();
				Long key = key(place.indexX(), place.indexZ());

				// A window that failed is left alone here. The first column to need it tries again.
				if (!windows.containsKey(key)) {
					CompletableFuture<ErodedWindow> fresh = new CompletableFuture<>();
					windows.put(key, fresh);

					return Optional.of(new SolveQueue.EarlySolve(
							() -> loadOrSolve(fresh, place.indexX(), place.indexZ()), window.soon()));
				}
			}

			return Optional.empty();
		}
	}

	private List<CompletableFuture<ErodedWindow>> windowsOf(final Fade fade) {
		List<CompletableFuture<ErodedWindow>> asked = new ArrayList<>(Fade.WINDOWS);

		// All are asked for before any is waited for, so they are solved side by side.
		for (int i = 0; i < Fade.WINDOWS; i++) {
			asked.add(fade.shares()[i] > 0.0 ? window(fade.indexX(i), fade.indexZ(i)) : null);
		}

		return asked;
	}

	/**
	 * Whether the ground here is solved, in memory or in the store, with all that streams are looked
	 * for on. Reading it then takes no solve, unless a steep river comes from further away.
	 */
	public boolean isKept(final double worldX, final double worldZ) {
		if (streams != null) {
			double reach = StreamMap.reach();

			return windowsWithin(worldX - reach, worldZ - reach, worldX + reach, worldZ + reach)
					.allMatch(place -> isKept(place[0], place[1]));
		}

		return isGroundKept(worldX, worldZ);
	}

	/** Whether the windows of a column are solved, in memory or in the store. */
	private boolean isGroundKept(final double worldX, final double worldZ) {
		Fade fade = fadeAt(worldX, worldZ);

		for (int i = 0; i < Fade.WINDOWS; i++) {
			if (fade.shares()[i] > 0.0 && !isKept(fade.indexX(i), fade.indexZ(i))) {
				return false;
			}
		}

		return true;
	}

	private boolean isKept(final long indexX, final long indexZ) {
		CompletableFuture<ErodedWindow> known;

		synchronized (windows) {
			known = windows.get(key(indexX, indexZ));
		}

		return known != null && known.isDone() && !known.isCompletedExceptionally()
				|| store.has(indexX, indexZ);
	}

	/** The height here if every window it needs is solved, or empty. Never starts a solve. */
	public OptionalDouble heightIfSolved(final double worldX, final double worldZ) {
		Fade fade = fadeAt(worldX, worldZ);
		List<CompletableFuture<ErodedWindow>> solved = new ArrayList<>(Fade.WINDOWS);

		synchronized (windows) {
			for (int i = 0; i < Fade.WINDOWS; i++) {
				CompletableFuture<ErodedWindow> known = fade.shares()[i] > 0.0
						? windows.get(key(fade.indexX(i), fade.indexZ(i))) : null;

				if (fade.shares()[i] > 0.0 && (known == null || !known.isDone()
						|| known.isCompletedExceptionally())) {
					return OptionalDouble.empty();
				}

				solved.add(known);
			}
		}

		if (streams != null && !streams.isReady(worldX, worldZ)) {
			return OptionalDouble.empty();
		}

		return OptionalDouble.of(finished(fade, solved, worldX, worldZ));
	}

	/** The four windows around a column, and how much each counts there. */
	private record Fade(long west, long north, double[] shares) {
		private static final int WINDOWS = 4;

		long indexX(final int i) {
			return west + i % 2;
		}

		long indexZ(final int i) {
			return north + i / 2;
		}

		double blend(
				final List<CompletableFuture<ErodedWindow>> windows,
				final ToDoubleFunction<ErodedWindow> read) {
			double blended = 0.0;

			for (int i = 0; i < WINDOWS; i++) {
				if (shares[i] > 0.0) {
					blended += shares[i] * read.applyAsDouble(Waiting.on(windows.get(i)));
				}
			}

			return blended;
		}
	}

	private Fade fadeAt(final double worldX, final double worldZ) {
		long west = (long) Math.floor(worldX / spacing);
		long north = (long) Math.floor(worldZ / spacing);
		double east = smoothstep(worldX / spacing - west);
		double south = smoothstep(worldZ / spacing - north);

		return new Fade(west, north, new double[] {
				(1.0 - east) * (1.0 - south), east * (1.0 - south),
				(1.0 - east) * south, east * south});
	}

	/**
	 * Whether all ground of a square is solved, with the streams in it. Reading a column there then
	 * takes milliseconds at most. Never starts a solve.
	 *
	 * @param reach blocks from the middle of the square to its sides
	 */
	public boolean isReady(final double worldX, final double worldZ, final double reach) {
		return placesWithin(worldX, worldZ, reach).allMatch(place ->
				(streams == null || streams.isReady(place[0], place[1])) && isGroundKept(place[0], place[1]));
	}

	/**
	 * Has all ground of a square solved, with the streams in it, and waits for it. A watcher is told
	 * of every window, also of those that are solved already.
	 */
	public void solveAround(final double worldX, final double worldZ, final double reach) {
		double[] square = StreamMap.groundFor(worldX - reach, worldZ - reach, worldX + reach, worldZ + reach);
		List<long[]> places = windowsWithin(square[0], square[1], square[2], square[3]).toList();
		places.forEach(place -> watch.want(place[0] * spacing, place[1] * spacing));
		List<CompletableFuture<ErodedWindow>> asked =
				places.stream().map(place -> window(place[0], place[1])).toList();

		for (int i = 0; i < asked.size(); i++) {
			ErodedWindow window = Waiting.on(asked.get(i));
			tellFinished(window, places.get(i)[0], places.get(i)[1]);
		}

		placesWithin(worldX, worldZ, reach).forEach(place -> heightAt(place[0], place[1]));
	}

	/** Places in a square, so close together that every stream in it is beside one of them. */
	private static Stream<double[]> placesWithin(final double worldX, final double worldZ, final double reach) {
		double step = StreamMap.fineness();
		int steps = (int) Math.ceil(reach / step);

		return IntStream.rangeClosed(-steps, steps).boxed()
				.flatMap(south -> IntStream.rangeClosed(-steps, steps)
						.mapToObj(east -> new double[] {worldX + east * step, worldZ + south * step}));
	}

	/** How many windows the ground and streams of a square need. */
	public int windowsAround(final double worldX, final double worldZ, final double reach) {
		double[] square = StreamMap.groundFor(worldX - reach, worldZ - reach, worldX + reach, worldZ + reach);

		return (int) windowsWithin(square[0], square[1], square[2], square[3]).count();
	}

	private static long key(final long indexX, final long indexZ) {
		return (indexX & 0xFFFFFFFFL) << 32 | (indexZ & 0xFFFFFFFFL);
	}

	private CompletableFuture<ErodedWindow> window(final long indexX, final long indexZ) {
		Long key = key(indexX, indexZ);
		CompletableFuture<ErodedWindow> fresh = new CompletableFuture<>();

		synchronized (windows) {
			CompletableFuture<ErodedWindow> known = windows.get(key);

			// A failed solve is tried again rather than failing its ground for good.
			if (known != null && !known.isCompletedExceptionally()) {
				return known;
			}

			windows.put(key, fresh);
		}

		watch.want(indexX * spacing, indexZ * spacing);

		// Read on this thread: a read takes milliseconds, and in the queue it would wait behind
		// solves that take seconds. The queue asks for early windows while it holds its own lock,
		// so it is never called from inside the lock above.
		if (!load(fresh, indexX, indexZ)) {
			SolveQueue.SHARED.submit(() -> solve(fresh, indexX, indexZ), () -> left);
		}

		return fresh;
	}

	private void loadOrSolve(
			final CompletableFuture<ErodedWindow> result, final long indexX, final long indexZ) {
		if (!load(result, indexX, indexZ)) {
			solve(result, indexX, indexZ);
		}
	}

	/** Settles a window from the store. False if it has to be solved. */
	private boolean load(
			final CompletableFuture<ErodedWindow> result, final long indexX, final long indexZ) {
		try {
			store.load(indexX, indexZ).ifPresent(window -> {
				result.complete(window);
				tellFinished(window, indexX, indexZ);
			});
		} catch (Throwable failure) {
			watch.giveUp(indexX * spacing, indexZ * spacing);
			result.completeExceptionally(failure);
		}

		return result.isDone();
	}

	private void tellFinished(final ErodedWindow window, final long indexX, final long indexZ) {
		watch.of(indexX * spacing, indexZ * spacing).ifPresent(making -> making.finish(() ->
				Relief.of(window::heightAt, indexX * spacing, indexZ * spacing, spacing, WindowSolver.SHOWN_CELL)));
	}

	/** Solves a window and hands it, or whatever went wrong, to those who wait for it. */
	private void solve(
			final CompletableFuture<ErodedWindow> result, final long indexX, final long indexZ) {
		ErodedWindow window;

		try {
			window = solve.window(indexX * spacing, indexZ * spacing);
		} catch (Throwable failure) {
			watch.giveUp(indexX * spacing, indexZ * spacing);
			result.completeExceptionally(failure);

			return;
		}

		// Whoever waits goes on before the window is stored.
		result.complete(window);
		tellFinished(window, indexX, indexZ);
		store.save(indexX, indexZ, window);
	}
}
