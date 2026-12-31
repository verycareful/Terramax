// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.command;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.erosion.Frost;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.geology.SandstoneKind;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.terrain.TerrainHeight;
import com.fury.terramax.core.world.DimensionBounds;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.core.world.WorldSettings;
import com.fury.terramax.worldgen.CoverBlocks;
import com.fury.terramax.worldgen.RockBlocks;
import com.fury.terramax.worldgen.TerrainColumns;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.DoubleFunction;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Compares the ground in generated chunks, the cover, snow and ice on it and the rocks down to
 * the bottom of the world, with the terrain {@code core} describes.
 *
 * <p>The expected terrain comes from a world built here from the level's seed, not from the one
 * the generator uses, so a generator given the wrong seed or version shows as a difference.
 *
 * <p>Both worlds solve their own erosion, which takes a minute or more a place. A thread of
 * the probe's own does the waiting: a dedicated server shuts itself down when one tick takes
 * longer than a minute.
 */
final class TerrainProbe {
	/**
	 * Where to look. The names describe seed 1, the simulator's default; with another seed the
	 * places are as comparable but not as varied.
	 */
	private static final List<Place> PLACES = List.of(
			new Place("collision foreland", 28_500, 57_000),
			new Place("collision wall", 34_500, 57_000),
			new Place("collision back slope", 36_000, 57_000),
			new Place("behind the collision", 46_500, 57_000),
			new Place("collision plateau", 54_000, 57_000),
			new Place("highest summit", 28_643, 41_306),
			new Place("trench", -38_894, 22_010),
			new Place("trench wall", -40_100, 21_407),
			new Place("plain", 28_643, 17_185),
			new Place("coast", 17_185, -60_000),
			new Place("rift", -36_196, -206_920),
			new Place("volcano", 193_940, 209_088),
			new Place("origin", 0, 0),
			new Place("a million blocks out", 1_000_000, 0),
			new Place("near the world border", 29_000_000, 0));

	private static final double WORST_PERCENTILE = 0.99;

	/** Below every block, for a column without water. */
	private static final int NO_WATER = Integer.MIN_VALUE;

	private TerrainProbe() {
	}

	private record Place(String name, int blockX, int blockZ) {
	}

	/**
	 * One generated chunk's columns.
	 *
	 * @param topSolid   the highest solid block
	 * @param topWater   the highest still water or ice above it, or {@link #NO_WATER}
	 * @param above      the block on top of it
	 * @param highest    the highest block that is not air
	 * @param blocks     every block from the bottom of the world up to the highest solid one
	 */
	private record Ground(
			ChunkPos pos, int[] topSolid, int[] topWater, BlockState[] above,
			BlockState[] highest, BlockState[][] blocks) {
	}

	/**
	 * One chunk's columns: ground minus terrain in blocks, columns with a wrong fluid, columns
	 * with thin snow or ice on water that is wrong, missing or too much, and rocks.
	 */
	private record Measured(
			double[] differences, int wrongFluids, int wrongFrost, RockCount rocks,
			double lowest, double highest) {
	}

	/**
	 * Blocks compared with the cover or rock expected there.
	 *
	 * @param wrong   another cover's or rock's block
	 * @param covered neither, such as ore or bedrock, so nothing to compare
	 */
	private record RockCount(long right, long wrong, long covered) {
		static final RockCount NONE = new RockCount(0, 0, 0);

		RockCount plus(final RockCount other) {
			return new RockCount(right + other.right, wrong + other.wrong, covered + other.covered);
		}

		@Override
		public String toString() {
			return String.format(Locale.ROOT, "blocks %d right, %d wrong, %d covered", right, wrong, covered);
		}
	}

	/** Starts a probe of the fixed places. False if the level is not a Terramax world. */
	static boolean start(final CommandSourceStack source) {
		return start(source, PLACES);
	}

	/** Starts a probe of the chunk around one block column. False if the level is not a Terramax world. */
	static boolean start(final CommandSourceStack source, final int blockX, final int blockZ) {
		return start(source, List.of(new Place("chosen place", blockX, blockZ)));
	}

	private static boolean start(final CommandSourceStack source, final List<Place> places) {
		ServerLevel level = source.getLevel();

		Optional<TerrainColumns> columns = TerrainColumns.of(level);

		if (columns.isEmpty()) {
			return false;
		}

		Thread thread = new Thread(() -> {
			try {
				run(source, places, columns.get());
			} catch (RuntimeException failure) {
				Terramax.LOGGER.error("Terrain probe failed", failure);
				source.getServer().execute(() ->
						source.sendFailure(Component.literal("Terrain probe failed: " + failure)));
			}
		}, "terramax-probe");
		thread.setDaemon(true);
		thread.start();

		return true;
	}

	/** Reports each place as soon as it is measured. */
	private static void run(
			final CommandSourceStack source, final List<Place> places, final TerrainColumns columns) {
		int version = columns.generationVersion();
		ServerLevel level = source.getLevel();
		long worldSeed = level.getSeed();
		TerrainHeight expected = TerramaxWorld.create(
				worldSeed, WorldSettings.forGenerationVersion(version)).terrain();
		report(source, "World seed %d, core seed %d, generation version %d",
				worldSeed, columns.world().seed(), version);

		List<double[]> all = new ArrayList<>();
		int wrongFluids = 0;
		int wrongFrost = 0;
		RockCount rocks = RockCount.NONE;

		for (Place place : places) {
			Measured measured = measure(generated(level, place).join(), expected);
			all.add(measured.differences());
			wrongFluids += measured.wrongFluids();
			wrongFrost += measured.wrongFrost();
			rocks = rocks.plus(measured.rocks());
			report(source, "%-22s %10d %8d  ground y %7.1f to %7.1f  %s  wrong fluid %d, frost %d  %s",
					place.name(), place.blockX(), place.blockZ(),
					measured.lowest(), measured.highest(),
					summary(measured.differences()), measured.wrongFluids(), measured.wrongFrost(),
					measured.rocks());
		}

		double[] every = all.stream().flatMapToDouble(Arrays::stream).toArray();
		report(source, "All %d columns: %s  wrong fluid %d, frost %d  %s",
				every.length, summary(every), wrongFluids, wrongFrost, rocks);
	}

	private static void report(final CommandSourceStack source, final String format, final Object... values) {
		Component line = Component.literal(String.format(Locale.ROOT, format, values));
		source.getServer().execute(() -> source.sendSuccess(() -> line, false));
	}

	/** Generates the chunk at a place and reads it on the server thread, which never waits for it. */
	private static CompletableFuture<Ground> generated(final ServerLevel level, final Place place) {
		ChunkPos pos = new ChunkPos(
				SectionPos.blockToSectionCoord(place.blockX()), SectionPos.blockToSectionCoord(place.blockZ()));

		return CompletableFuture
				.supplyAsync(() -> level.getChunkSource()
						.addTicketAndLoadWithRadius(TicketType.SPAWN_SEARCH, pos, 0), level.getServer())
				.thenCompose(loading -> loading)
				.thenApplyAsync(ignored -> read(level.getChunk(pos.x(), pos.z())), level.getServer());
	}

	private static Ground read(final ChunkAccess chunk) {
		ChunkPos chunkPos = chunk.getPos();
		int[] topSolid = new int[SectionPos.SECTION_SIZE * SectionPos.SECTION_SIZE];
		int[] topWater = new int[topSolid.length];
		BlockState[] above = new BlockState[topSolid.length];
		BlockState[] highest = new BlockState[topSolid.length];
		BlockState[][] blocks = new BlockState[topSolid.length][];

		for (int i = 0; i < topSolid.length; i++) {
			int blockX = blockX(chunkPos, i);
			int blockZ = blockZ(chunkPos, i);
			BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(
					blockX, chunk.getHeight(Heightmap.Types.WORLD_SURFACE, blockX, blockZ), blockZ);
			highest[i] = chunk.getBlockState(pos);
			topWater[i] = NO_WATER;

			while (!isGround(chunk.getBlockState(pos))) {
				if (topWater[i] == NO_WATER && isStillWater(chunk.getBlockState(pos))) {
					topWater[i] = pos.getY();
				}

				pos.move(0, -1, 0);
			}

			topSolid[i] = pos.getY();
			above[i] = chunk.getBlockState(pos.move(0, 1, 0));
			blocks[i] = column(chunk, blockX, blockZ, topSolid[i]);
		}

		return new Ground(chunkPos, topSolid, topWater, above, highest, blocks);
	}

	/** Ground, rather than what floats or lies on it. Powder snow stops nothing but fills blocks. */
	private static boolean isGround(final BlockState state) {
		return state.is(Blocks.POWDER_SNOW)
				|| state.isSolid() && !state.is(CoverBlocks.FROZEN_WATER.getBlock());
	}

	private static BlockState[] column(
			final ChunkAccess chunk, final int blockX, final int blockZ, final int topY) {
		BlockState[] blocks = new BlockState[topY - DimensionBounds.MIN_Y + 1];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(blockX, 0, blockZ);

		for (int i = 0; i < blocks.length; i++) {
			blocks[i] = chunk.getBlockState(pos.setY(DimensionBounds.MIN_Y + i));
		}

		return blocks;
	}

	private static Measured measure(final Ground ground, final TerrainHeight expected) {
		double[] differences = new double[ground.topSolid().length];
		double lowest = Double.POSITIVE_INFINITY;
		double highest = Double.NEGATIVE_INFINITY;
		int wrongFluids = 0;
		int wrongFrost = 0;
		RockCount rocks = RockCount.NONE;

		for (int i = 0; i < differences.length; i++) {
			int blockX = blockX(ground.pos(), i);
			int blockZ = blockZ(ground.pos(), i);
			TerrainColumn column = expected.columnAt(blockX, blockZ);
			double terrain = column.surface() + DimensionBounds.SEA_LEVEL;
			GroundCover cover = expected.coverAt(blockX, blockZ, column);
			rocks = rocks.plus(compare(
					ground.blocks()[i], cover, column.surface(),
					expected.rocksAt(blockX, blockZ),
					expected.sandstoneAt(blockX, blockZ, column)));

			// The ground is the top face of its highest block.
			differences[i] = ground.topSolid()[i] + 1 - terrain;
			lowest = Math.min(lowest, terrain);
			highest = Math.max(highest, terrain);

			if (!fluidIsRight(ground.topSolid()[i], ground.topWater()[i], column)) {
				wrongFluids++;
			}

			if (!frostIsRight(ground.above()[i], ground.highest()[i], cover, column.surface())) {
				wrongFrost++;
			}
		}

		return new Measured(differences, wrongFluids, wrongFrost, rocks, lowest, highest);
	}

	private static RockCount compare(
			final BlockState[] blocks, final GroundCover cover, final double surface,
			final DoubleFunction<Rock> rocks, final SandstoneKind sandstone) {
		int topY = TerrainColumns.topBlockOf(surface);
		long right = 0;
		long wrong = 0;

		for (int i = 0; i < blocks.length; i++) {
			if (!RockBlocks.isRock(blocks[i]) && !CoverBlocks.isLoose(blocks[i])) {
				continue;
			}

			int blockY = DimensionBounds.MIN_Y + i;
			BlockState covering = CoverBlocks.at(cover, topY - blockY);
			BlockState described = covering != null ? covering
					: RockBlocks.of(rocks.apply(TerrainColumns.middleOf(blockY)), sandstone);

			if (blocks[i] == described) {
				right++;
			} else {
				wrong++;
			}
		}

		return new RockCount(right, wrong, blocks.length - right - wrong);
	}

	private static int blockX(final ChunkPos pos, final int column) {
		return pos.getBlockX(column % SectionPos.SECTION_SIZE);
	}

	private static int blockZ(final ChunkPos pos, final int column) {
		return pos.getBlockZ(column / SectionPos.SECTION_SIZE);
	}

	private static boolean frostIsRight(
			final BlockState above, final BlockState highest, final GroundCover cover, final double surface) {
		BlockState snow = CoverBlocks.layersOn(cover, surface);
		boolean snowRight = snow == null ? !above.is(Blocks.SNOW) : above == snow;

		return snowRight && (cover.frost().kind() == Frost.Kind.FROZEN_WATER)
				== (highest == CoverBlocks.FROZEN_WATER);
	}

	/** Water or ice up to the column's level on ground below it, and none on ground above it. */
	private static boolean fluidIsRight(final int topSolid, final int topWater, final TerrainColumn column) {
		if (column.isDry()) {
			return topWater == NO_WATER;
		}

		int level = TerrainColumns.topWaterBlockOf(column);

		return topWater == (topSolid < level ? level : NO_WATER);
	}

	/** Water that stays where it is, frozen or not. What runs down a fall is not part of any level. */
	private static boolean isStillWater(final BlockState state) {
		return state == CoverBlocks.FROZEN_WATER
				|| state.getFluidState().is(FluidTags.WATER) && state.getFluidState().isSource();
	}

	private static String summary(final double[] differences) {
		double[] sizes = Arrays.stream(differences).map(Math::abs).sorted().toArray();

		return String.format(Locale.ROOT, "off by median %.2f, p99 %.2f, worst %.2f",
				sizes[sizes.length / 2],
				sizes[(int) (WORST_PERCENTILE * (sizes.length - 1))],
				sizes[sizes.length - 1]);
	}
}
