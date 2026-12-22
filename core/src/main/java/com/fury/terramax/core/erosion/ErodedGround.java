package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.terrain.HeightField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.ToDoubleFunction;

/**
 * The eroded surface of the whole world, solved in overlapping windows.
 *
 * <p>Up to four windows cover a column. Each counts fully at its centre and not at all where
 * its usable square ends, so no window's edge shows. Which windows count, and for how much,
 * follows from the position alone, so the height never depends on what was asked before.
 *
 * <p>The first column in a new area waits for its windows. Later ones only read them.
 */
public final class ErodedGround implements HeightField {
	/** Windows solved at once, in the whole process. Each needs about a gigabyte meanwhile. */
	private static final int SOLVES_AT_ONCE = 2;

	private static final long IDLE_SECONDS = 30L;

	/**
	 * Threads that do nothing else.
	 *
	 * <p>Solving on the asking thread could lock up the game: while a chunk worker waits for
	 * its part of a parallel loop it may pick up another chunk, and that chunk may need the
	 * very window the worker is in the middle of.
	 */
	private static final ExecutorService SOLVERS = createSolvers();

	private final Solve solve;
	private final double spacing;

	/** Most recently used last. Guarded by itself. */
	private final Map<Long, CompletableFuture<ErodedWindow>> windows;

	/** Solves the window around a centre. */
	@FunctionalInterface
	public interface Solve {
		ErodedWindow window(double centreX, double centreZ);
	}

	public ErodedGround(final Solve solve, final ErosionSettings.Window settings) {
		this.solve = solve;
		this.spacing = settings.spacing();
		this.windows = new LinkedHashMap<>(16, 0.75f, true) {
			private static final long serialVersionUID = 1L;

			@Override
			protected boolean removeEldestEntry(
					final Map.Entry<Long, CompletableFuture<ErodedWindow>> eldest) {
				return size() > settings.cacheLimit();
			}
		};
	}

	private static ExecutorService createSolvers() {
		ThreadPoolExecutor pool = new ThreadPoolExecutor(
				SOLVES_AT_ONCE, SOLVES_AT_ONCE, IDLE_SECONDS, TimeUnit.SECONDS,
				new LinkedBlockingQueue<>(), task -> {
					Thread thread = new Thread(task, "terramax-erosion");
					thread.setDaemon(true);

					return thread;
				});
		pool.allowCoreThreadTimeOut(true);

		return pool;
	}

	@Override
	public double heightAt(final double worldX, final double worldZ) {
		Fade fade = fadeAt(worldX, worldZ);

		return fade.blend(windowsOf(fade), window -> window.heightAt(worldX, worldZ));
	}

	/** The loose ground lying on the rock here. Solves what it needs, as {@link #heightAt} does. */
	public LooseGround looseAt(final double worldX, final double worldZ) {
		Fade fade = fadeAt(worldX, worldZ);
		List<CompletableFuture<ErodedWindow>> solved = windowsOf(fade);

		return new LooseGround(
				fade.blend(solved, window -> window.looseAt(worldX, worldZ).depth()),
				fade.blend(solved, window -> window.looseAt(worldX, worldZ).rubble()));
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

	private List<CompletableFuture<ErodedWindow>> windowsOf(final Fade fade) {
		List<CompletableFuture<ErodedWindow>> asked = new ArrayList<>(Fade.WINDOWS);

		// All are asked for before any is waited for, so they are solved side by side.
		for (int i = 0; i < Fade.WINDOWS; i++) {
			asked.add(fade.shares()[i] > 0.0 ? window(fade.indexX(i), fade.indexZ(i)) : null);
		}

		return asked;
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

		return OptionalDouble.of(fade.blend(solved, window -> window.heightAt(worldX, worldZ)));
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
					blended += shares[i] * read.applyAsDouble(windows.get(i).join());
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

	private static long key(final long indexX, final long indexZ) {
		return (indexX & 0xFFFFFFFFL) << 32 | (indexZ & 0xFFFFFFFFL);
	}

	private CompletableFuture<ErodedWindow> window(final long indexX, final long indexZ) {
		Long key = key(indexX, indexZ);

		synchronized (windows) {
			CompletableFuture<ErodedWindow> known = windows.get(key);

			// A failed solve is tried again rather than failing its ground for good.
			if (known != null && !known.isCompletedExceptionally()) {
				return known;
			}

			CompletableFuture<ErodedWindow> fresh = CompletableFuture.supplyAsync(
					() -> solve.window(indexX * spacing, indexZ * spacing), SOLVERS);
			windows.put(key, fresh);

			return fresh;
		}
	}
}
