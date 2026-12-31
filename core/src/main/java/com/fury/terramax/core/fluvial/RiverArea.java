// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.fluvial.ChannelNetwork.Segment;
import com.fury.terramax.core.fluvial.Rivers.Piece;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.PackedValues;
import com.fury.terramax.core.util.SolvedFiles;
import com.fury.terramax.core.util.Waiting;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.DoubleConsumer;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The rivers and lakes of one square of the world.
 *
 * <p><b>Two areas agree on every river they share, because each holds all of it.</b> How much
 * water a river carries follows from everything upstream, and how low its bed lies from
 * everything downstream. {@link WholeBasins} solves enough of the world around the area for that.
 * What is left has the same ground and the same order of working in any lattice that holds it,
 * and comes out the same to the last bit.
 */
public final class RiverArea {
	/** Share of the time for an area after which the coarse solve is done, and after which its water is routed. */
	private static final double COARSE_SHARE = 0.33;
	private static final double ROUTED_SHARE = 0.5;

	/** Cells past the area whose channels a search from inside it can reach. */
	private static final int SEARCH_CELLS = 32;

	/** Cells past the area from which a river can still bend into it. */
	private static final int RIVER_CELLS = 5;

	private final double marginBlocks;
	private final boolean settled;
	private final double spacing;
	private final double originX;
	private final double originZ;
	private final int side;
	private final ChannelNetwork channels;
	private final List<RiverTree> trees;

	private final int[][] treesNear;

	/** The finished rivers of each tree, once somebody needs them. Wide views never do. */
	private final AtomicReferenceArray<CompletableFuture<Rivers>> rivers;

	/** The lakes of the whole lattice, since rivers of the area may run far outside it. */
	private final LakeLevels lakes;

	private final boolean[] terminalLake;
	private final boolean[] playa;
	private final boolean[] endorheic;

	/** Level the ground of each cell wears down to. */
	private final float[] shore;

	/** Level of the dry floor that a cell drains to, or {@link StandingWater#NO_FLAT}. */
	private final float[] driedLevel;

	/** Level that sediment fills a cell of a closed basin to, or {@link StandingWater#NO_FLAT}. */
	private final float[] flat;

	/** Where the water of each cell ends up, as a cell of the world. At sea, the cell itself. */
	private final long[] mouth;

	private final int risingCells;

	/**
	 * How two areas describe the ground both hold.
	 *
	 * @param shared    cells and pieces of channel in it, or points of finished rivers
	 * @param different those the two do not agree on
	 */
	public record Comparison(int shared, int different) {
	}

	private RiverArea(
			final WholeBasins basins, final HeightField uplift, final DrainageSettings settings) {
		FlowLattice flow = basins.flow();
		LatticeSquare kept = basins.area().grown(SEARCH_CELLS);
		this.marginBlocks = basins.margins().widest() * settings.areaMarginBlocks();
		this.settled = basins.settled();
		this.spacing = flow.spacing();
		this.originX = flow.originX() + kept.firstX() * spacing;
		this.originZ = flow.originZ() + kept.firstZ() * spacing;
		this.side = kept.side();

		StandingWater standing = basins.water();
		double[] catchment = new double[flow.size()];
		flow.gather(i -> 1.0, i -> 1.0, catchment);
		int[] mouths = flow.mouths();
		this.lakes = new LakeLevels(flow, standing, mouths, uplift,
				settings.lakes().leastDepth()).ready();

		ChannelCourses courses = new ChannelCourses(flow, standing, catchment, settings);
		this.channels = new ChannelNetwork(courses.within(kept),
				originX, originZ, side * spacing, settings.bucketSizeBlocks());
		this.trees = new RiverTrees(
				flow, standing, settings, courses.beds(), mouths,
				basins.gain(), basins.retention())
				.near(kept.grown(RIVER_CELLS - SEARCH_CELLS));
		this.treesNear = treesNear();
		this.rivers = new AtomicReferenceArray<>(trees.size());

		int cells = side * side;
		boolean[] closed = standing.endorheic(mouths);
		this.terminalLake = new boolean[cells];
		this.playa = new boolean[cells];
		this.endorheic = new boolean[cells];
		this.mouth = new long[cells];
		this.shore = new float[cells];
		this.flat = new float[cells];
		this.driedLevel = new float[cells];

		for (int c = 0; c < cells; c++) {
			int i = kept.inLattice(flow, c);
			terminalLake[c] = standing.isTerminal(i);
			playa[c] = standing.isPlaya(i);
			endorheic[c] = closed[i];
			shore[c] = (float) Math.min(0.0, standing.restLevel(mouths[i]));
			flat[c] = (float) standing.flat(i);
			driedLevel[c] = standing.isPlaya(mouths[i])
					? (float) standing.restLevel(mouths[i]) : StandingWater.NO_FLAT;
			mouth[c] = flow.worldCell(standing.isDrowned(i) ? i : mouths[i]);
		}

		this.risingCells = (int) IntStream.range(0, cells)
				.map(c -> kept.inLattice(flow, c))
				.filter(i -> flow.downstream(i) >= 0
						&& flow.filled(flow.downstream(i)) > flow.filled(i))
				.count();
	}

	private RiverArea(
			final DataInputStream in, final HeightField uplift, final DrainageSettings settings)
			throws IOException {
		this.marginBlocks = in.readDouble();
		this.settled = in.readBoolean();
		this.spacing = in.readDouble();
		this.originX = in.readDouble();
		this.originZ = in.readDouble();
		this.side = in.readInt();
		this.risingCells = in.readInt();
		this.channels = new ChannelNetwork(ChannelNetwork.segmentsFrom(in),
				originX, originZ, side * spacing, settings.bucketSizeBlocks());
		this.lakes = LakeLevels.readFrom(in, uplift, settings.lakes().leastDepth());

		int treeCount = in.readInt();
		List<RiverTree> found = new ArrayList<>();

		for (int t = 0; t < treeCount; t++) {
			found.add(RiverTree.readFrom(in));
		}

		this.trees = List.copyOf(found);
		this.treesNear = treesNear();
		this.rivers = new AtomicReferenceArray<>(trees.size());

		int cells = side * side;
		this.terminalLake = new boolean[cells];
		this.playa = new boolean[cells];
		this.endorheic = new boolean[cells];
		this.mouth = new long[cells];

		for (int c = 0; c < cells; c++) {
			terminalLake[c] = in.readBoolean();
			playa[c] = in.readBoolean();
			endorheic[c] = in.readBoolean();
		}

		for (int c = 0; c < cells; c++) {
			mouth[c] = in.readLong();
		}

		this.shore = PackedValues.readFloats(in, side);
		this.flat = PackedValues.readFloats(in, side);
		this.driedLevel = PackedValues.readFloats(in, side);
	}

	/** Must run before any river is shaped, which changes the trees. */
	private void writeTo(final DataOutputStream out) throws IOException {
		out.writeDouble(marginBlocks);
		out.writeBoolean(settled);
		out.writeDouble(spacing);
		out.writeDouble(originX);
		out.writeDouble(originZ);
		out.writeInt(side);
		out.writeInt(risingCells);
		channels.writeTo(out);
		lakes.writeTo(out);
		out.writeInt(trees.size());

		for (RiverTree tree : trees) {
			tree.writeTo(out);
		}

		for (int c = 0; c < mouth.length; c++) {
			out.writeBoolean(terminalLake[c]);
			out.writeBoolean(playa[c]);
			out.writeBoolean(endorheic[c]);
		}

		for (long cell : mouth) {
			out.writeLong(cell);
		}

		PackedValues.writeFloats(out, shore, side);
		PackedValues.writeFloats(out, flat, side);
		PackedValues.writeFloats(out, driedLevel, side);
	}

	/** How areas are kept in files: as solved, with their rivers not shaped yet. */
	static SolvedFiles.Format<RiverArea> format(final HeightField uplift, final DrainageSettings settings) {
		return new SolvedFiles.Format<>() {
			@Override
			public String suffix() {
				return "rivers";
			}

			@Override
			public void write(final RiverArea area, final DataOutputStream out) throws IOException {
				area.writeTo(out);
			}

			@Override
			public RiverArea read(final DataInputStream in) throws IOException {
				return new RiverArea(in, uplift, settings);
			}
		};
	}

	/**
	 * Solves the area with these numbers, counted in areas from the world's origin.
	 *
	 * @param uplift     the land itself, for the shores of lakes
	 * @param coarseLand the same land at the nodes of {@link DrainageSettings#coarse}
	 * @param progress   told what share is done, now and then
	 */
	static RiverArea solve(
			final long areaX, final long areaZ, final HeightField uplift,
			final LandNodes land, final LandNodes coarseLand, final DrainageSettings settings,
			final DoubleConsumer progress) {
		double around = (SEARCH_CELLS + ChannelCourses.SMOOTHING_PASSES + 1) * settings.latticeBlocks();

		// A coarse solve takes next to no time and mostly finds the margins the fine one needs.
		WholeBasins.Margins margins = WholeBasins.of(areaX, areaZ, coarseLand, settings.coarse(),
				around, WholeBasins.LEAST_MARGINS, null, () -> { }).margins();
		progress.accept(COARSE_SHARE);

		return new RiverArea(
				WholeBasins.of(areaX, areaZ, land, settings, around, margins, uplift,
						() -> progress.accept(ROUTED_SHARE)), uplift, settings);
	}

	/** How far past the area had to be solved, on the side that needed most. */
	public double marginBlocks() {
		return marginBlocks;
	}

	/** False where a river of this area reached further than an area may look. */
	public boolean settled() {
		return settled;
	}

	/** Cells whose water would have to rise to leave them. Anything but 0 is a defect. */
	public int risingCells() {
		return risingCells;
	}

	/**
	 * Compares the finished rivers that two areas both hold, to the last bit. Shapes them all,
	 * which takes seconds.
	 */
	Comparison compareRivers(final RiverArea other, final RiverShaper shaper) {
		Map<Long, RiverStem> mine = new HashMap<>();
		int shared = 0;
		int different = 0;

		for (int t = 0; t < trees.size(); t++) {
			if (other.holds(trees.get(t))) {
				rivers(t, shaper);
				trees.get(t).stems().forEach(stem -> mine.put(stem.spring, stem));
			}
		}

		for (int t = 0; t < other.trees.size(); t++) {
			if (!holds(other.trees.get(t))) {
				continue;
			}

			other.rivers(t, shaper);

			for (RiverStem stem : other.trees.get(t).stems()) {
				RiverStem same = mine.get(stem.spring);
				shared += stem.points();
				different += same != null && Arrays.equals(same.x, stem.x)
						&& Arrays.equals(same.z, stem.z) && Arrays.equals(same.flow, stem.flow)
						&& Arrays.equals(same.level, stem.level) ? 0 : stem.points();
			}
		}

		return new Comparison(shared, different);
	}

	/** Whether this area has the tree as well. */
	private boolean holds(final RiverTree tree) {
		long spring = tree.stems().getFirst().spring;

		return trees.stream().anyMatch(own -> own.stems().getFirst().spring == spring);
	}

	/** Compares the lakes and channels of two areas where they overlap, to the last bit. */
	public Comparison compare(final RiverArea other) {
		int offsetX = (int) Math.round((other.originX - originX) / spacing);
		int offsetZ = (int) Math.round((other.originZ - originZ) / spacing);
		int shared = 0;
		int different = 0;

		for (int z = Math.max(0, offsetZ); z < Math.min(side, side + offsetZ); z++) {
			for (int x = Math.max(0, offsetX); x < Math.min(side, side + offsetX); x++) {
				int mine = z * side + x;
				int theirs = (z - offsetZ) * side + x - offsetX;
				shared++;

				if (!sameLake(x, z, other)
						|| terminalLake[mine] != other.terminalLake[theirs]
						|| playa[mine] != other.playa[theirs]
						|| endorheic[mine] != other.endorheic[theirs]
						|| shore[mine] != other.shore[theirs]
						|| flat[mine] != other.flat[theirs]
						|| driedLevel[mine] != other.driedLevel[theirs]
						|| mouth[mine] != other.mouth[theirs]) {
					different++;
				}
			}
		}

		Set<Segment> all = channelsInside(other);
		Set<Segment> both = new HashSet<>(all);
		Set<Segment> theirs = other.channelsInside(this);
		all.addAll(theirs);
		both.retainAll(theirs);

		return new Comparison(shared + all.size(), different + all.size() - both.size());
	}

	private boolean sameLake(final int x, final int z, final RiverArea other) {
		double worldX = originX + (x + 0.5) * spacing;
		double worldZ = originZ + (z + 0.5) * spacing;

		return lakeSurfaceAt(worldX, worldZ) == other.lakeSurfaceAt(worldX, worldZ);
	}

	/** The channels that start well inside another area as well, so that both must hold them. */
	private Set<Segment> channelsInside(final RiverArea other) {
		double border = 2.0 * spacing;
		double reach = side * spacing - border;

		return IntStream.range(0, channels.size()).mapToObj(channels::segment)
				.filter(piece -> piece.x0() > Math.max(originX, other.originX) + border
						&& piece.z0() > Math.max(originZ, other.originZ) + border
						&& piece.x0() < Math.min(originX, other.originX) + reach
						&& piece.z0() < Math.min(originZ, other.originZ) + reach)
				.collect(Collectors.toSet());
	}

	ChannelNetwork channels() {
		return channels;
	}

	/**
	 * The large rivers beside a point as planned, with their bends and water. The first to ask for a tree waits
	 * while it is shaped.
	 */
	RiversBeside riversBeside(
			final double worldX, final double worldZ, final RiverShaper shaper) {
		int[] near = treesNear[cellAt(worldX, worldZ)];

		if (near == null) {
			return RiversBeside.NONE;
		}

		List<Piece> pieces = new ArrayList<>();
		List<SteepReach> reaches = new ArrayList<>();

		for (int tree : near) {
			Rivers rivers = rivers(tree, shaper);
			Piece[] found = rivers.near(worldX, worldZ);
			SteepReach[] steep = rivers.reachesNear(worldX, worldZ);

			if (found != null) {
				Collections.addAll(pieces, found);
			}

			if (steep != null) {
				Collections.addAll(reaches, steep);
			}
		}

		return pieces.isEmpty() && reaches.isEmpty() ? RiversBeside.NONE
				: new RiversBeside(pieces, reaches, shaper.ragged());
	}

	/** Shapes all rivers that can bend into the part of a rectangle that lies in this area. */
	void shapeRivers(
			final double west, final double north, final double east, final double south,
			final RiverShaper shaper) {
		int firstX = Math.clamp((int) Math.floor((west - originX) / spacing), SEARCH_CELLS, side - SEARCH_CELLS);
		int firstZ = Math.clamp((int) Math.floor((north - originZ) / spacing), SEARCH_CELLS, side - SEARCH_CELLS);
		int endX = Math.clamp((int) Math.ceil((east - originX) / spacing), SEARCH_CELLS, side - SEARCH_CELLS);
		int endZ = Math.clamp((int) Math.ceil((south - originZ) / spacing), SEARCH_CELLS, side - SEARCH_CELLS);
		BitSet wanted = new BitSet();

		for (int z = firstZ; z < endZ; z++) {
			for (int x = firstX; x < endX; x++) {
				int[] near = treesNear[z * side + x];

				if (near != null) {
					Arrays.stream(near).forEach(wanted::set);
				}
			}
		}

		// Trees another thread is busy with come last, and only this thread waits for them: a pool
		// whose threads wait has hardly any left to shape with.
		wanted.stream().parallel().filter(tree -> rivers.get(tree) == null)
				.forEach(tree -> rivers(tree, shaper));
		wanted.stream().forEach(tree -> rivers(tree, shaper));
	}

	private Rivers rivers(final int tree, final RiverShaper shaper) {
		CompletableFuture<Rivers> known = rivers.get(tree);

		if (known != null) {
			return Waiting.on(known);
		}

		CompletableFuture<Rivers> mine = new CompletableFuture<>();

		if (!rivers.compareAndSet(tree, null, mine)) {
			return rivers(tree, shaper);
		}

		try {
			shaper.shape(trees.get(tree), lakes);
			mine.complete(Rivers.of(trees.get(tree),
					originX + SEARCH_CELLS * spacing, originZ + SEARCH_CELLS * spacing,
					(side - 2 * SEARCH_CELLS) * spacing));
		} catch (RuntimeException | Error failure) {
			// Later readers try again rather than wait for good.
			rivers.set(tree, null);
			mine.completeExceptionally(failure);

			throw failure;
		}

		return mine.join();
	}

	/** For each cell, the trees with a river that can bend to it. */
	private int[][] treesNear() {
		int[][] near = new int[side * side][];

		for (int t = 0; t < trees.size(); t++) {
			for (RiverStem stem : trees.get(t).stems()) {
				for (int k = 0; k < stem.cellX.length; k++) {
					int cellX = (int) Math.floor((stem.cellX[k] - originX) / spacing);
					int cellZ = (int) Math.floor((stem.cellZ[k] - originZ) / spacing);

					for (int z = Math.max(0, cellZ - RIVER_CELLS);
							z <= Math.min(side - 1, cellZ + RIVER_CELLS); z++) {
						for (int x = Math.max(0, cellX - RIVER_CELLS);
								x <= Math.min(side - 1, cellX + RIVER_CELLS); x++) {
							near[z * side + x] = with(near[z * side + x], t);
						}
					}
				}
			}
		}

		return near;
	}

	/** Trees are added in order, so one that is there already is the last. */
	private static int[] with(final int[] trees, final int tree) {
		if (trees == null) {
			return new int[] {tree};
		}

		if (trees[trees.length - 1] == tree) {
			return trees;
		}

		int[] more = Arrays.copyOf(trees, trees.length + 1);
		more[trees.length] = tree;

		return more;
	}

	/**
	 * Standing water level at a point, or {@link DrainageSample#NO_LAKE}. Known slightly outside
	 * a lake as well: the shore is drawn where the finished ground crosses the level.
	 */
	double lakeSurfaceAt(final double worldX, final double worldZ) {
		return lakes.levelAt(worldX, worldZ);
	}

	/** True where this point sits on a dried-out closed basin floor. */
	boolean playaAt(final double worldX, final double worldZ) {
		return playa[cellAt(worldX, worldZ)];
	}

	/** True where this point is under a lake that never reaches its spill point. */
	boolean terminalLakeAt(final double worldX, final double worldZ) {
		return terminalLake[cellAt(worldX, worldZ)];
	}

	/** True where water at this point never reaches the sea. */
	boolean endorheicAt(final double worldX, final double worldZ) {
		return endorheic[cellAt(worldX, worldZ)];
	}

	/** See {@link DrainageMap#shoreAt}. */
	double shoreAt(final double worldX, final double worldZ) {
		return shore[cellAt(worldX, worldZ)];
	}

	/**
	 * See {@link DrainageMap#sedimentAt}.
	 *
	 * @param leastShare share of the ground around a place from which a level counts there
	 */
	double sedimentAt(final double worldX, final double worldZ, final double leastShare) {
		return Math.max(highestAround(flat, worldX, worldZ, leastShare),
				highestAround(driedLevel, worldX, worldZ, leastShare));
	}

	/** The highest value that enough of the four cells around a point share. */
	private double highestAround(
			final float[] levels, final double worldX, final double worldZ, final double leastShare) {
		double a = (worldX - originX) / spacing - 0.5;
		double b = (worldZ - originZ) / spacing - 0.5;
		int first = (int) Math.floor(b) * side + (int) Math.floor(a);
		double east = a - Math.floor(a);
		double south = b - Math.floor(b);
		int[] cells = {first, first + 1, first + side, first + side + 1};
		double[] shares = {(1.0 - east) * (1.0 - south), east * (1.0 - south),
				(1.0 - east) * south, east * south};
		double highest = StandingWater.NO_FLAT;

		for (int cell : cells) {
			double share = 0.0;

			for (int k = 0; k < cells.length; k++) {
				share += levels[cells[k]] == levels[cell] ? shares[k] : 0.0;
			}

			if (share >= leastShare) {
				highest = Math.max(highest, levels[cell]);
			}
		}

		return highest;
	}

	long mouthAt(final double worldX, final double worldZ) {
		return mouth[cellAt(worldX, worldZ)];
	}

	private int cellAt(final double worldX, final double worldZ) {
		return (int) Math.floor((worldZ - originZ) / spacing) * side
				+ (int) Math.floor((worldX - originX) / spacing);
	}
}
