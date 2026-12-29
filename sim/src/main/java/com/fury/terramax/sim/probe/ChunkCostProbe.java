// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.sim.probe;

import com.fury.terramax.sim.TerrainModel;

/**
 * Time to describe every column of one chunk, single threaded.
 *
 * <p><b>Read the caveat before quoting a number from this.</b> Chunk timings swing
 * further between runs than between builds. The same build read 14.84, 11.43 and 11.49
 * ms on three consecutive passes in one JVM, and room temperature moves them. A
 * performance delta claimed from one reading against one reading is not a result, and
 * one was published in a commit message before this was understood.
 *
 * <p>Takes an optional pass count, defaulting to one. Passing three is how the
 * command line uses it, because one reading is not a measurement and seeing the spread
 * is the only honest way to read the middle of it.
 *
 * <p>Timed over ground that is already solved. The first column in a new area waits for
 * climate, rivers and erosion windows, which is reported on its own line: it is paid once
 * for millions of columns.
 */
public final class ChunkCostProbe implements Probe {
	/**
	 * Corners of the squares measured: a collision range, which has margins in reach, and
	 * a plate interior, which searches further before it finds none. Each lies inside one
	 * group of four windows.
	 */
	private static final double[][] ORIGINS = {{34_900.0, 57_500.0}, {-348_100.0, 75_900.0}};

	private static final int SQUARE_CHUNKS = 10;
	private static final int BENCH_CHUNKS = 2 * SQUARE_CHUNKS * SQUARE_CHUNKS;
	private static final double CHUNK_BUDGET_MS = 5.0;

	/** Chunk edge in blocks. */
	private static final int CHUNK = 16;

	@Override
	public String name() {
		return "chunk-cost";
	}

	@Override
	public String description() {
		return "milliseconds to build one chunk surface; takes an optional pass count";
	}

	@Override
	public ProbeResult run(final TerrainModel model, final ProbeContext context) {
		int passes = context.has(0) ? context.intArg(0) : 1;
		TerrainModel.Snapshot world = model.snapshot();

		ProbeResult.Builder out = ProbeResult.titled("");

		prepare(world, out);

		for (int pass = 0; pass < passes; pass++) {
			measure(world, out);
		}

		return out.build();
	}

	/** Solves the ground under every square, and lets the compiler finish with the path. */
	private static void prepare(final TerrainModel.Snapshot world, final ProbeResult.Builder out) {
		long start = System.nanoTime();

		for (int chunk = 0; chunk < BENCH_CHUNKS; chunk++) {
			buildChunk(world, chunk);
		}

		out.blank();
		out.row("Solving the ground under %d squares, and warming up: %.1f s",
				ORIGINS.length, (System.nanoTime() - start) / 1e9);
	}

	private static void measure(final TerrainModel.Snapshot world, final ProbeResult.Builder out) {
		long start = System.nanoTime();

		for (int chunk = 0; chunk < BENCH_CHUNKS; chunk++) {
			buildChunk(world, chunk);
		}

		double elapsedMs = (System.nanoTime() - start) / 1_000_000.0;
		double perChunk = elapsedMs / BENCH_CHUNKS;
		int columns = BENCH_CHUNKS * CHUNK * CHUNK;

		out.blank();
		out.row("Generation cost, single-threaded:");
		out.row("  %,d columns over %d chunks in %,.0f ms", columns, BENCH_CHUNKS, elapsedMs);
		out.row("  %.2f ms per chunk surface", perChunk);
		out.row("  %,.0f columns per second", columns / (elapsedMs / 1000.0));

		// A rough budget. Vanilla spends a few ms per chunk on terrain shape, and a
		// generator wanting to keep up with a player flying needs to stay in that
		// region across the whole worker pool.
		if (perChunk > CHUNK_BUDGET_MS) {
			out.row("  *** OVER BUDGET: %.2f ms against a %.0f ms target", perChunk, CHUNK_BUDGET_MS);
		}
	}

	/** Asks for every column of a chunk in full, as the game does. */
	private static void buildChunk(final TerrainModel.Snapshot world, final int chunk) {
		double[] origin = ORIGINS[chunk % ORIGINS.length];
		int place = chunk / ORIGINS.length;
		double baseX = origin[0] + place % SQUARE_CHUNKS * (double) CHUNK;
		double baseZ = origin[1] + place / SQUARE_CHUNKS * (double) CHUNK;

		for (int cz = 0; cz < CHUNK; cz++) {
			for (int cx = 0; cx < CHUNK; cx++) {
				world.terrain().columnAt(baseX + cx, baseZ + cz);
			}
		}
	}
}
