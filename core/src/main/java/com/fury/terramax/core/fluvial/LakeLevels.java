package com.fury.terramax.core.fluvial;

import java.util.Arrays;

/** The lakes of a lattice, held only where there are some. */
final class LakeLevels {
	/** Cells along the side of a tile. */
	private static final int TILE = 32;

	/** Cells past its shore at which a lake's level is still known, so that a shore can be found. */
	private static final int REACH = 1;

	/** Stands for no lake at all. */
	static final int NONE = -1;

	private final double originX;
	private final double originZ;
	private final double cell;
	private final int width;
	private final int depth;
	private final int tilesAcross;

	/** Null where no lake is within reach. */
	private final Tile[] tiles;

	/** For each lake its level, and the cell where its water ends up. */
	private float[] levels = new float[0];
	private int[] basins = new int[0];

	/**
	 * @param lake   number of the lake over a cell, or {@link LakeLevels#NONE}
	 * @param beside the highest level at the cell or within reach of it
	 */
	private record Tile(int[] lake, float[] beside) {
	}

	/** @param mouths the cell where each cell's water ends up */
	LakeLevels(final FlowLattice flow, final StandingWater water, final int[] mouths) {
		this.originX = flow.originX();
		this.originZ = flow.originZ();
		this.cell = flow.spacing();
		this.width = flow.width();
		this.depth = flow.depth();
		this.tilesAcross = (width + TILE - 1) / TILE;
		this.tiles = new Tile[tilesAcross * ((depth + TILE - 1) / TILE)];

		for (int i = 0; i < flow.size(); i++) {
			if (water.level(i) == DrainageSample.NO_LAKE) {
				continue;
			}

			int x = flow.cellX(i);
			int z = flow.cellZ(i);

			for (int nz = Math.max(0, z - REACH); nz <= Math.min(depth - 1, z + REACH); nz++) {
				for (int nx = Math.max(0, x - REACH); nx <= Math.min(width - 1, x + REACH); nx++) {
					float[] beside = tile(nx, nz).beside;
					int c = inTile(nx, nz);
					beside[c] = Math.max(beside[c], (float) water.level(i));
				}
			}
		}

		number(flow, water, mouths);
	}

	/** Numbers the waters whose cells touch. */
	private void number(final FlowLattice flow, final StandingWater water, final int[] mouths) {
		int[] open = new int[flow.size()];
		int count = 0;

		for (int start = 0; start < flow.size(); start++) {
			if (water.level(start) == DrainageSample.NO_LAKE
					|| lakeOver(flow.cellX(start), flow.cellZ(start)) != NONE) {
				continue;
			}

			int lake = count++;

			if (count > levels.length) {
				levels = Arrays.copyOf(levels, 2 * count);
				basins = Arrays.copyOf(basins, 2 * count);
			}

			levels[lake] = (float) water.level(start);
			basins[lake] = mouths[start];
			int top = 0;
			open[top++] = start;
			tile(flow.cellX(start), flow.cellZ(start))
					.lake[inTile(flow.cellX(start), flow.cellZ(start))] = lake;

			while (top > 0) {
				int i = open[--top];
				int x = flow.cellX(i);
				int z = flow.cellZ(i);

				for (int nz = Math.max(0, z - 1); nz <= Math.min(depth - 1, z + 1); nz++) {
					for (int nx = Math.max(0, x - 1); nx <= Math.min(width - 1, x + 1); nx++) {
						int j = flow.index(nx, nz);

						if (water.level(j) == water.level(start) && mouths[j] == mouths[start]
								&& lakeOver(nx, nz) == NONE) {
							tile(nx, nz).lake[inTile(nx, nz)] = lake;
							open[top++] = j;
						}
					}
				}
			}
		}
	}

	private int lakeOver(final int x, final int z) {
		return tile(x, z).lake[inTile(x, z)];
	}

	private Tile tile(final int x, final int z) {
		int t = z / TILE * tilesAcross + x / TILE;

		if (tiles[t] == null) {
			tiles[t] = new Tile(new int[TILE * TILE], new float[TILE * TILE]);
			Arrays.fill(tiles[t].lake, NONE);
			Arrays.fill(tiles[t].beside, Float.NEGATIVE_INFINITY);
		}

		return tiles[t];
	}

	private static int inTile(final int x, final int z) {
		return z % TILE * TILE + x % TILE;
	}

	/**
	 * Water level of the lake a point lies in or right beside, or {@link DrainageSample#NO_LAKE}.
	 * There is water where the ground is lower.
	 */
	double levelAt(final double worldX, final double worldZ) {
		int x = (int) Math.floor((worldX - originX) / cell);
		int z = (int) Math.floor((worldZ - originZ) / cell);
		Tile tile = tiles[z / TILE * tilesAcross + x / TILE];

		return tile == null ? DrainageSample.NO_LAKE : tile.beside[inTile(x, z)];
	}

	/**
	 * The lake a point lies in or right beside, or {@link #NONE}, out of those whose water ends in
	 * one place. A river may ask for those of its own basin alone: a neighbouring basin may
	 * reach past the lattice, and its lakes with it.
	 *
	 * <p>Waters that stand at one level but do not touch count as lakes of their own.
	 *
	 * @param basin that place, as a cell of the lattice
	 * @return a number for {@link #levelOf}. Of several lakes the highest
	 */
	int lakeAt(final double worldX, final double worldZ, final int basin) {
		int x = (int) Math.floor((worldX - originX) / cell);
		int z = (int) Math.floor((worldZ - originZ) / cell);
		Tile near = tiles[z / TILE * tilesAcross + x / TILE];
		int found = NONE;

		if (near == null || near.beside[inTile(x, z)] == Float.NEGATIVE_INFINITY) {
			return found;
		}

		for (int nz = Math.max(0, z - REACH); nz <= Math.min(depth - 1, z + REACH); nz++) {
			for (int nx = Math.max(0, x - REACH); nx <= Math.min(width - 1, x + REACH); nx++) {
				Tile tile = tiles[nz / TILE * tilesAcross + nx / TILE];

				if (tile == null || tile.lake[inTile(nx, nz)] == NONE) {
					continue;
				}

				int lake = tile.lake[inTile(nx, nz)];

				if (basins[lake] == basin && (found == NONE || levels[lake] > levels[found])) {
					found = lake;
				}
			}
		}

		return found;
	}

	double levelOf(final int lake) {
		return lake == NONE ? DrainageSample.NO_LAKE : levels[lake];
	}
}
