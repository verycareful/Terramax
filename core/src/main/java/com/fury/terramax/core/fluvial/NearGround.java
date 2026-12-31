// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The ground around rivers, read between nodes 32 blocks apart.
 *
 * <p>A bending river asks for the ground beside it over a thousand times, nearly always at
 * nearly the same places. Safe to share between threads.
 */
final class NearGround {
	private static final double WIDE_CELL = 32.0;

	/** Cells along the side of a tile. */
	private static final int TILE = 16;
	private static final int NODES = TILE + 1;

	private final HeightField ground;
	private final double cell;
	private final double tileBlocks;
	private final Map<Long, double[]> tiles = new ConcurrentHashMap<>();

	NearGround(final HeightField ground) {
		this(ground, WIDE_CELL);
	}

	/** @param cell blocks between the heights that are read */
	NearGround(final HeightField ground, final double cell) {
		this.ground = ground;
		this.cell = cell;
		this.tileBlocks = cell * TILE;
	}

	/** A reader for one thread, which keeps the tiles it used last at hand. */
	Reader reader() {
		return new Reader();
	}

	private double[] make(final long tileX, final long tileZ) {
		double[] heights = new double[NODES * NODES];

		for (int c = 0; c < heights.length; c++) {
			heights[c] = ground.heightAt(
					tileX * tileBlocks + c % NODES * cell, tileZ * tileBlocks + c / NODES * cell);
		}

		return heights;
	}

	final class Reader {
		/** Tiles at hand along each axis, a power of two. */
		private static final int KEPT = 8;

		private final long[] keys = new long[KEPT * KEPT];
		private final double[][] recent = new double[KEPT * KEPT][];

		double at(final double x, final double z) {
			long tileX = (long) Math.floor(x / tileBlocks);
			long tileZ = (long) Math.floor(z / tileBlocks);
			double[] heights = tile(tileX, tileZ);
			double a = (x - tileX * tileBlocks) / cell;
			double b = (z - tileZ * tileBlocks) / cell;
			int i = Math.min(TILE - 1, (int) a);
			int j = Math.min(TILE - 1, (int) b);
			int c = j * NODES + i;
			double u = a - i;
			double v = b - j;

			return (heights[c] * (1.0 - u) + heights[c + 1] * u) * (1.0 - v)
					+ (heights[c + NODES] * (1.0 - u) + heights[c + NODES + 1] * u) * v;
		}

		private double[] tile(final long tileX, final long tileZ) {
			long key = FlowLattice.worldCell(tileX, tileZ);
			int slot = (int) (tileZ & KEPT - 1) * KEPT + (int) (tileX & KEPT - 1);

			if (recent[slot] == null || keys[slot] != key) {
				recent[slot] = tiles.computeIfAbsent(key, k -> make(tileX, tileZ));
				keys[slot] = key;
			}

			return recent[slot];
		}
	}
}
