// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/**
 * Decides which window is solved next, for the whole process.
 *
 * <p>Windows somebody waits for come first and use every core. Early ones, which nobody waits
 * for yet, are solved one at a time on some of the cores, and only start while nothing else is
 * solved. Windows of a world that has been closed come after all of these. They are still solved, as
 * a thread of that world may be waiting for them.
 */
final class SolveQueue {
	/** Windows solved at once where there is memory for it. */
	private static final int MOST_SOLVES = 2;

	private static final long MEGABYTE = 1L << 20;

	/** Memory a window needs while it is solved. */
	private static final long MEMORY_PER_SOLVE = 1_250 * MEGABYTE;

	/** Memory left to the game, and to the rivers and the solved ground that are kept. */
	private static final long MEMORY_FOR_THE_REST = 3_000 * MEGABYTE;

	/**
	 * Windows solved at once in this process, at least one. Decides how long the ground takes, never
	 * how it turns out: a window depends on its place alone.
	 */
	private static final int SOLVES_AT_ONCE = solvesWithin(Runtime.getRuntime().maxMemory());

	/** One core in this many works on an early window. The rest are left to the game. */
	private static final int CORES_PER_EARLY_CORE = 4;

	/** The same for a window needed soon, where being late would hold up the game more. */
	private static final int CORES_PER_SOON_CORE = 2;

	private static final long IDLE_SECONDS = 30L;

	static final SolveQueue SHARED = new SolveQueue();

	/**
	 * Threads that do nothing else.
	 *
	 * <p>Solving on the asking thread could lock up the game: while a chunk worker waits for
	 * its part of a parallel loop it may pick up another chunk, and that chunk may need the
	 * very window the worker is in the middle of.
	 */
	private final ExecutorService solvers = createSolvers();

	/** A parallel loop started inside a pool stays in it, which is what limits an early solve. */
	private final ForkJoinPool earlyCores = oneCoreIn(CORES_PER_EARLY_CORE);
	private final ForkJoinPool soonCores = oneCoreIn(CORES_PER_SOON_CORE);

	private final Queue<Urgent> urgent = new ArrayDeque<>();
	private final Set<EarlySource> earlySources = new LinkedHashSet<>();
	private int running;

	/** Has windows worth solving before anybody needs them. */
	@FunctionalInterface
	interface EarlySource {
		/** Hands over the next solve, or nothing if none is left. Must not call the queue. */
		Optional<EarlySolve> next();
	}

	/** @param soon whether somebody is about to need it */
	record EarlySolve(Runnable solve, boolean soon) {
	}

	/** @param left whether the world it belongs to has been closed */
	private record Urgent(Runnable solve, BooleanSupplier left) {
	}

	private SolveQueue() {
	}

	private static int solvesWithin(final long memory) {
		return (int) Math.clamp((memory - MEMORY_FOR_THE_REST) / MEMORY_PER_SOLVE, 1, MOST_SOLVES);
	}

	private static ForkJoinPool oneCoreIn(final int cores) {
		return new ForkJoinPool(
				Math.max(1, Runtime.getRuntime().availableProcessors() / cores));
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

	/**
	 * Solves this before any early window.
	 *
	 * @param left whether the world it belongs to has been closed, asked again until it is its turn
	 */
	synchronized void submit(final Runnable solve, final BooleanSupplier left) {
		urgent.add(new Urgent(solve, left));
		startNext();
	}

	/** Takes early solves from here until it runs out. */
	synchronized void offerEarly(final EarlySource source) {
		earlySources.add(source);
		startNext();
	}

	private void startNext() {
		while (running < SOLVES_AT_ONCE) {
			Optional<Runnable> next = nextUrgent(false);

			if (next.isEmpty()) {
				break;
			}

			start(next.get());
		}

		if (running == 0) {
			nextEarly().ifPresent(early -> start(() ->
					(early.soon() ? soonCores : earlyCores).submit(early.solve()).join()));
		}

		if (running == 0) {
			nextUrgent(true).ifPresent(this::start);
		}
	}

	/** Takes out the first urgent solve of a world that is open, or of one that has been closed. */
	private Optional<Runnable> nextUrgent(final boolean ofClosed) {
		for (Iterator<Urgent> waiting = urgent.iterator(); waiting.hasNext();) {
			Urgent next = waiting.next();

			if (next.left().getAsBoolean() == ofClosed) {
				waiting.remove();

				return Optional.of(next.solve());
			}
		}

		return Optional.empty();
	}

	private Optional<EarlySolve> nextEarly() {
		while (!earlySources.isEmpty()) {
			EarlySource source = earlySources.iterator().next();
			Optional<EarlySolve> solve = source.next();

			if (solve.isPresent()) {
				return solve;
			}

			earlySources.remove(source);
		}

		return Optional.empty();
	}

	private void start(final Runnable solve) {
		running++;
		solvers.execute(() -> {
			try {
				solve.run();
			} finally {
				finished();
			}
		});
	}

	private synchronized void finished() {
		running--;
		startNext();
	}
}
