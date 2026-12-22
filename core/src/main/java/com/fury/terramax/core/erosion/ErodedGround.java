package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.terrain.HeightField;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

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

	private final WindowSolver solver;
	private final double spacing;

	/** Most recently used last. Guarded by itself. */
	private final Map<Long, CompletableFuture<ErodedWindow>> windows;

	public ErodedGround(final WindowSolver solver, final ErosionSettings.Window settings) {
		this.solver = solver;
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
		long west = (long) Math.floor(worldX / spacing);
		long north = (long) Math.floor(worldZ / spacing);
		double east = smoothstep(worldX / spacing - west);
		double south = smoothstep(worldZ / spacing - north);

		double[] shares = {
				(1.0 - east) * (1.0 - south), east * (1.0 - south),
				(1.0 - east) * south, east * south};
		List<CompletableFuture<ErodedWindow>> asked = new ArrayList<>(shares.length);

		// All are asked for before any is waited for, so they are solved side by side.
		for (int i = 0; i < shares.length; i++) {
			asked.add(shares[i] > 0.0 ? window(west + i % 2, north + i / 2) : null);
		}

		double height = 0.0;

		for (int i = 0; i < shares.length; i++) {
			if (shares[i] > 0.0) {
				height += shares[i] * asked.get(i).join().heightAt(worldX, worldZ);
			}
		}

		return height;
	}

	private CompletableFuture<ErodedWindow> window(final long indexX, final long indexZ) {
		Long key = (indexX & 0xFFFFFFFFL) << 32 | (indexZ & 0xFFFFFFFFL);

		synchronized (windows) {
			CompletableFuture<ErodedWindow> known = windows.get(key);

			// A failed solve is tried again rather than failing its ground for good.
			if (known != null && !known.isCompletedExceptionally()) {
				return known;
			}

			CompletableFuture<ErodedWindow> fresh = CompletableFuture.supplyAsync(
					() -> solver.solve(indexX * spacing, indexZ * spacing), SOLVERS);
			windows.put(key, fresh);

			return fresh;
		}
	}
}
