// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SharedResults;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.IntConsumer;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/** The lakes of a lattice, held only where there are some. */
final class LakeLevels {
	/** Cells along the side of a tile. */
	private static final int TILE = 32;

	/** Cells past its shore at which a lake's level is always known, so that a shore can be found. */
	private static final int BESIDE = 1;

	/** Steps between two cells whose reaches touch. */
	private static final int REACHES_TOUCH = 2 * LakeShore.REACH + 1;

	/** Cells between a gap and the ground it leads to. */
	private static final int GAP_REACH = 4;

	/** Blocks that water has to stand lower beside a lake for it to run out there. */
	private static final double LEAST_DROP = 1.0;

	/** Stands for no lake at all. */
	private static final int NONE = -1;

	private final double originX;
	private final double originZ;
	private final double cell;
	private final int width;
	private final int depth;
	private final int tilesAcross;

	/** Null where no lake is within reach. */
	private final Tile[] tiles;

	/** For each lake its level, the cell where its water ends up, and one of its own cells. */
	private float[] levels = new float[0];
	private int[] basins = new int[0];
	private int[] starts = new int[0];
	private int count;

	/** Each lake at its full level. */
	private final LakeShore.Water[] whole;

	private final LakeShore.Frame frame;

	/**
	 * For each lake the first of those it shares a shore with: they stand at one level, and so close
	 * that low ground between the nodes may join them.
	 */
	private int[] sharers = new int[0];

	/** The shore of each first lake, once somebody asks. Most lakes of a lattice lie far from its area. */
	private final SharedResults<LakeShore> shores = new SharedResults<>(Integer.MAX_VALUE);

	/**
	 * @param lake    number of the lake over a cell, or {@link LakeLevels#NONE}
	 * @param near    the lakes that may get to the cell, in rising order, or null for none
	 */
	private record Tile(int[] lake, int[][] near) {
	}

	/**
	 * @param mouths the cell where each cell's water ends up
	 * @param ground the land the lattice was read from
	 * @param leastDepth depth in blocks below which there is no lake
	 */
	LakeLevels(
			final FlowLattice flow, final StandingWater water, final int[] mouths,
			final HeightField ground, final double leastDepth) {
		this.originX = flow.originX();
		this.originZ = flow.originZ();
		this.cell = flow.spacing();
		this.width = flow.width();
		this.depth = flow.depth();
		this.frame = new LakeShore.Frame(ground, originX, originZ, cell, width, depth,
				leastDepth);
		this.tilesAcross = (width + TILE - 1) / TILE;
		this.tiles = new Tile[tilesAcross * ((depth + TILE - 1) / TILE)];

		number(flow, water, mouths);
		this.whole = new LakeShore.Water[count];
		Arrays.setAll(whole, lake -> new LakeShore.Water(levels[lake]));
	}

	/** Reads lakes that {@link #writeTo} wrote. Get them {@link #ready}. */
	private LakeLevels(
			final DataInputStream in, final HeightField ground, final double leastDepth) throws IOException {
		this.originX = in.readDouble();
		this.originZ = in.readDouble();
		this.cell = in.readDouble();
		this.width = in.readInt();
		this.depth = in.readInt();
		this.frame = new LakeShore.Frame(ground, originX, originZ, cell, width, depth, leastDepth);
		this.tilesAcross = (width + TILE - 1) / TILE;
		this.tiles = new Tile[tilesAcross * ((depth + TILE - 1) / TILE)];
		this.count = in.readInt();
		this.levels = new float[count];
		this.basins = new int[count];
		this.starts = new int[count];

		for (int lake = 0; lake < count; lake++) {
			levels[lake] = in.readFloat();
			basins[lake] = in.readInt();
			starts[lake] = in.readInt();
		}

		for (int t = in.readInt(); t != NONE; t = in.readInt()) {
			int[] lake = new int[TILE * TILE];

			for (int c = 0; c < lake.length; c++) {
				lake[c] = in.readInt();
			}

			tiles[t] = new Tile(lake, new int[TILE * TILE][]);
		}

		this.whole = new LakeShore.Water[count];
		Arrays.setAll(whole, lake -> new LakeShore.Water(levels[lake]));
	}

	/** Writes where the lakes lie. Their shores are found again from the ground. */
	void writeTo(final DataOutputStream out) throws IOException {
		out.writeDouble(originX);
		out.writeDouble(originZ);
		out.writeDouble(cell);
		out.writeInt(width);
		out.writeInt(depth);
		out.writeInt(count);

		for (int lake = 0; lake < count; lake++) {
			out.writeFloat(levels[lake]);
			out.writeInt(basins[lake]);
			out.writeInt(starts[lake]);
		}

		for (int t = 0; t < tiles.length; t++) {
			// Some tiles are only near a lake. Those are made again.
			if (tiles[t] != null && Arrays.stream(tiles[t].lake).anyMatch(lake -> lake != NONE)) {
				out.writeInt(t);

				for (int lake : tiles[t].lake) {
					out.writeInt(lake);
				}
			}
		}

		out.writeInt(NONE);
	}

	/**
	 * @param ground     the land the lattice was read from
	 * @param leastDepth depth in blocks below which there is no lake
	 */
	static LakeLevels readFrom(
			final DataInputStream in, final HeightField ground, final double leastDepth) throws IOException {
		return new LakeLevels(in, ground, leastDepth).ready();
	}

	/** Gets ready to answer for places. Gaps are found without. */
	LakeLevels ready() {
		findNear();
		findSharers();

		return this;
	}

	/** Numbers the waters whose cells touch. */
	private void number(final FlowLattice flow, final StandingWater water, final int[] mouths) {
		int[] open = new int[flow.size()];

		for (int start = 0; start < flow.size(); start++) {
			if (water.level(start) == DrainageSample.NO_LAKE
					|| lakeOver(flow.cellX(start), flow.cellZ(start)) != NONE) {
				continue;
			}

			int lake = count++;

			if (count > levels.length) {
				levels = Arrays.copyOf(levels, 2 * count);
				basins = Arrays.copyOf(basins, 2 * count);
				starts = Arrays.copyOf(starts, 2 * count);
			}

			levels[lake] = (float) water.level(start);
			basins[lake] = mouths[start];
			starts[lake] = start;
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

	private void findNear() {
		for (int lake = 0; lake < count; lake++) {
			int number = lake;
			int[] alone = {lake};
			forEachCell(starts[lake], 1, other -> other == number, i -> frame.forEachAround(i, LakeShore.REACH, j -> {
				int[][] near = tile(j % width, j / width).near;
				int c = inTile(j % width, j / width);
				near[c] = near[c] == null ? alone : with(near[c], number);
			}));
		}
	}

	/** Lakes are added in order, so one that is there already is the last. */
	private static int[] with(final int[] lakes, final int lake) {
		if (lakes[lakes.length - 1] == lake) {
			return lakes;
		}

		int[] more = Arrays.copyOf(lakes, lakes.length + 1);
		more[lakes.length] = lake;

		return more;
	}

	private void findSharers() {
		sharers = new int[starts.length];
		Arrays.fill(sharers, NONE);

		for (int lake = 0; lake < count; lake++) {
			if (sharers[lake] == NONE) {
				int first = lake;
				forEachSharing(first, i -> sharers[lakeOver(i % width, i / width)] = first);
			}
		}
	}

	/** Every cell of a lake and of all that share its shore. */
	private void forEachSharing(final int first, final IntConsumer cells) {
		forEachCell(starts[first], REACHES_TOUCH, lake -> levels[lake] == levels[first], cells);
	}

	/** Every cell of such lakes that can be got to in steps of this many cells. */
	private void forEachCell(
			final int start, final int step, final IntPredicate lakes, final IntConsumer cells) {
		Set<Integer> found = new HashSet<>();
		ArrayDeque<Integer> open = new ArrayDeque<>();
		found.add(start);
		open.add(start);

		while (!open.isEmpty()) {
			int i = open.remove();
			cells.accept(i);
			frame.forEachAround(i, step, j -> {
				int lake = lakeOver(j % width, j / width);

				if (lake != NONE && lakes.test(lake) && found.add(j)) {
					open.add(j);
				}
			});
		}
	}

	private LakeShore shore(final int lake) {
		return shores.at(sharers[lake], 0, () -> findShore(sharers[lake]));
	}

	private LakeShore findShore(final int first) {
		Set<Integer> own = cellsSharing(first);

		return new LakeShore(frame, levels[first], own, along(own, i -> true));
	}

	private Set<Integer> cellsSharing(final int first) {
		Set<Integer> own = new HashSet<>();
		forEachSharing(first, own::add);

		return own;
	}

	/** Such cells beside a lake, and those of its own that touch them. */
	private Set<Integer> along(final Set<Integer> own, final IntPredicate wanted) {
		Set<Integer> beside = new HashSet<>();
		own.forEach(i -> frame.forEachAround(i, BESIDE, j -> {
			if (!own.contains(j) && !beside.contains(j) && wanted.test(j)) {
				beside.add(j);
			}
		}));
		Set<Integer> along = new HashSet<>(beside);
		beside.forEach(i -> frame.forEachAround(i, 1, j -> {
			if (own.contains(j)) {
				along.add(j);
			}
		}));

		return along;
	}

	/** A lake in which no gap was found, told by its first cell, level and size. */
	record Tight(int cell, float level, int size) {
	}

	/**
	 * Where lakes would run out at gaps the lattice has not seen.
	 *
	 * @param rest  where water comes to rest over a cell
	 * @param tight lakes not to look at again. Takes those found to have no gap
	 */
	List<LakeShore.Gap> gaps(final IntToDoubleFunction rest, final Set<Tight> tight) {
		return IntStream.range(0, count).parallel()
				.mapToObj(lake -> gaps(lake, rest, tight)).flatMap(List::stream).toList();
	}

	private List<LakeShore.Gap> gaps(
			final int lake, final IntToDoubleFunction rest, final Set<Tight> tight) {
		Set<Integer> own = new HashSet<>();
		forEachCell(starts[lake], 1, other -> other == lake, own::add);
		Tight known = new Tight(starts[lake], levels[lake], own.size());

		if (tight.contains(known)) {
			return List.of();
		}

		IntPredicate wayOut = i -> lakeOver(i % width, i / width) != lake
				&& rest.applyAsDouble(i) <= levels[lake] - LEAST_DROP;
		// Another lake as high has gaps of its own.
		IntPredicate enters = i -> wayOut.test(i)
				|| lakeOver(i % width, i / width) == NONE && frame.isNear(i, GAP_REACH, wayOut);
		Set<Integer> along = along(own, enters);
		List<LakeShore.Gap> found = along.isEmpty() ? List.of()
				: LakeShore.gaps(frame, levels[lake], own, along, enters, wayOut);

		if (found.isEmpty()) {
			tight.add(known);
		}

		return found;
	}

	/** Reads without making a tile, since many threads ask at once. */
	private int lakeOver(final int x, final int z) {
		Tile tile = tiles[z / TILE * tilesAcross + x / TILE];

		return tile == null ? NONE : tile.lake[inTile(x, z)];
	}

	private Tile tile(final int x, final int z) {
		int t = z / TILE * tilesAcross + x / TILE;

		if (tiles[t] == null) {
			tiles[t] = new Tile(new int[TILE * TILE], new int[TILE * TILE][]);
			Arrays.fill(tiles[t].lake, NONE);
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
		return levelOf(highestLake(worldX, worldZ, lake -> true));
	}

	/**
	 * The water a point lies in or right beside, or null, out of the lakes whose water ends in
	 * one place. A river may ask for those of its own basin alone: a neighbouring basin may
	 * reach past the lattice, and its lakes with it.
	 *
	 * <p>Waters that stand at one level but do not touch count as lakes of their own.
	 *
	 * @param basin that place, as a cell of the lattice
	 * @return of several the highest. The same object all over one lake
	 */
	LakeShore.Water lakeAt(final double worldX, final double worldZ, final int basin) {
		return highestLake(worldX, worldZ, lake -> basins[lake] == basin);
	}

	private LakeShore.Water highestLake(
			final double worldX, final double worldZ, final IntPredicate wanted) {
		double cellsX = (worldX - originX) / cell;
		double cellsZ = (worldZ - originZ) / cell;
		int x = (int) Math.floor(cellsX);
		int z = (int) Math.floor(cellsZ);
		Tile tile = tiles[z / TILE * tilesAcross + x / TILE];
		int[] near = tile == null ? null : tile.near[inTile(x, z)];
		LakeShore.Water found = null;
		int foundLake = NONE;

		if (near == null) {
			return null;
		}

		for (int lake : near) {
			if (!wanted.test(lake) || found != null && levels[lake] < found.level) {
				continue;
			}

			LakeShore.Water water = shore(lake).at(z * width + x, isUnder(sharers[lake], x, z),
					cellsX - x, cellsZ - z);

			if (water == LakeShore.WHOLE) {
				water = whole[lake];
			}

			// Of two that share a shore, the one right beside the cell.
			if (water != null && (found == null || water.level > found.level
					|| water.level == found.level && !isBeside(foundLake, x, z)
							&& isBeside(lake, x, z))) {
				found = water;
				foundLake = lake;
			}
		}

		return found;
	}

	private boolean isBeside(final int lake, final int x, final int z) {
		for (int nz = Math.max(0, z - BESIDE); nz <= Math.min(depth - 1, z + BESIDE); nz++) {
			for (int nx = Math.max(0, x - BESIDE); nx <= Math.min(width - 1, x + BESIDE); nx++) {
				if (lakeOver(nx, nz) == lake) {
					return true;
				}
			}
		}

		return false;
	}

	/** Whether the lattice has a cell under a lake that shares this shore. */
	private boolean isUnder(final int first, final int x, final int z) {
		int lake = lakeOver(x, z);

		return lake != NONE && sharers[lake] == first;
	}

	static double levelOf(final LakeShore.Water lake) {
		return lake == null ? DrainageSample.NO_LAKE : lake.level;
	}
}
