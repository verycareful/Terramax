// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.command;

import com.fury.terramax.Terramax;
import com.fury.terramax.block.WorkedStone;
import com.fury.terramax.core.site.CastlePlan;
import com.fury.terramax.core.site.CastleSite;
import com.fury.terramax.core.site.CastleSites;
import com.fury.terramax.core.world.DimensionBounds;
import com.fury.terramax.worldgen.RockBlocks;
import com.fury.terramax.worldgen.TerrainColumns;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Builds a rough castle on the best site near a place, to show whether a mountain can draw one.
 *
 * <p>The site is looked for on a thread of its own, since its ground may have to be solved. Blocks
 * are set on the server's thread, a chunk at a time.
 */
final class CastleTrial {
	/** Blocks of rock that every wall and tower goes down into. */
	private static final int FOOTING = 3;

	/** Blocks above changed ground and walls that are cleared of trees and other plants. */
	private static final int PLANT_HEIGHT = 32;

	/** Blocks the roof of the keep rises for each block towards its middle. */
	private static final int ROOF_PITCH = 2;

	/** Sends the blocks to players without having their neighbours react, which would drop plants. */
	private static final int QUIETLY = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

	private static final BlockState AIR = Blocks.AIR.defaultBlockState();

	private CastleTrial() {
	}

	/** The stone of the mountain, worked. */
	private record Stone(BlockState wall, BlockState corner, BlockState roof) {
		/** Rock that comes out whole when mined has no cobble, so its walls are of bricks. */
		static Stone of(final BlockState rock) {
			WorkedStone.Worked worked = WorkedStone.ALL.stream()
					.filter(stone -> stone.rock() == rock.getBlock()).findFirst().orElseThrow();

			return new Stone(worked.cobbled().orElse(worked.bricks()).block().defaultBlockState(),
					worked.smooth().block().defaultBlockState(), worked.polished().block().defaultBlockState());
		}
	}

	/**
	 * What happens to one column, in heights of blocks.
	 *
	 * @param ground   the top of the ground before anything is built
	 * @param cut      its top afterwards
	 * @param top      the highest block of the wall or tower, or {@code cut} for the court
	 * @param roof     blocks of roof or battlement on that
	 * @param openFrom the lowest block of a way through, above {@code openTo} for none
	 */
	private record Column(
			int x, int z, int ground, int cut, int top, int roof, BlockState body, BlockState crown,
			int openFrom, int openTo) {
		boolean isBuilt() {
			return top > cut;
		}

		boolean isUntouched() {
			return top == ground;
		}
	}

	/** Starts the search. False if the level is not a Terramax world. */
	static boolean start(final CommandSourceStack source, final int number, final int radius) {
		ServerLevel level = source.getLevel();
		Optional<TerrainColumns> columns = TerrainColumns.of(level);

		if (columns.isEmpty()) {
			return false;
		}

		BlockPos origin = BlockPos.containing(source.getPosition());
		Thread thread = new Thread(() -> {
			try {
				run(source, columns.get(), origin, number, radius);
			} catch (RuntimeException failure) {
				Terramax.LOGGER.error("The castle failed", failure);
				source.getServer().execute(() ->
						source.sendFailure(Component.literal("The castle failed: " + failure)));
			}
		}, "terramax-castle");
		thread.setDaemon(true);
		thread.start();
		report(source, "Looking for a site within %d blocks. New ground takes minutes...", radius);

		return true;
	}

	private static void run(
			final CommandSourceStack source, final TerrainColumns columns, final BlockPos origin,
			final int number, final int radius) {
		List<CastleSite> sites = CastleSites.near(columns.world(), origin.getX(), origin.getZ(), radius);

		if (sites.size() < number) {
			report(source, "Only %d sites for a castle within %d blocks", sites.size(), radius);

			return;
		}

		CastleSite site = sites.get(number - 1);
		CastlePlan plan = CastlePlan.on(columns.world(), site);
		Map<ChunkPos, List<Column>> chunks = new LinkedHashMap<>();

		for (Column column : columnsOf(plan, columns)) {
			chunks.computeIfAbsent(
					ChunkPos.containing(new BlockPos(column.x(), 0, column.z())), ignored -> new ArrayList<>()).add(column);
		}

		ServerLevel level = source.getLevel();
		int unsupported = 0;

		for (Map.Entry<ChunkPos, List<Column>> chunk : chunks.entrySet()) {
			unsupported += built(level, chunk.getKey(), chunk.getValue()).join();
		}

		report(source, "Castle %d of %d: keep at %d %d %d, gate at %d %d %d, %d towers, %d columns over air",
				number, sites.size(),
				plan.keep().x(), TerrainColumns.topBlockOf(plan.keep().top()), plan.keep().z(),
				Math.round(plan.gate().x()), TerrainColumns.topBlockOf(plan.gate().floor()) + 1,
				Math.round(plan.gate().z()), plan.towers().size(), unsupported);
	}

	private static void report(final CommandSourceStack source, final String format, final Object... values) {
		Component line = Component.literal(String.format(Locale.ROOT, format, values));
		source.getServer().execute(() -> source.sendSuccess(() -> line, false));
	}

	private static List<Column> columnsOf(final CastlePlan plan, final TerrainColumns terrain) {
		List<CastlePlan.Part> parts = plan.parts();
		Stone stone = stoneAt(plan.keep(), terrain);
		int minX = parts.stream().mapToInt(CastlePlan.Part::minX).min().orElseThrow();
		int minZ = parts.stream().mapToInt(CastlePlan.Part::minZ).min().orElseThrow();
		int maxX = parts.stream().mapToInt(CastlePlan.Part::maxX).max().orElseThrow();
		int maxZ = parts.stream().mapToInt(CastlePlan.Part::maxZ).max().orElseThrow();
		List<Column> columns = new ArrayList<>();

		for (int x = minX; x <= maxX; x++) {
			for (int z = minZ; z <= maxZ; z++) {
				Optional<CastlePlan.Part> part = partAt(parts, x, z);

				if (part.isPresent() || plan.court().contains(x, z)) {
					double ground = terrain.at(x, z).surface();
					int top = TerrainColumns.topBlockOf(ground);
					int cut = TerrainColumns.topBlockOf(plan.court().groundAt(ground));
					columns.add(part.isPresent() ? column(plan, parts, part.get(), x, z, top, cut, stone)
							: new Column(x, z, top, cut, cut, 0, AIR, AIR, 0, -1));
				}
			}
		}

		return columns;
	}

	private static Stone stoneAt(final CastlePlan.Tower keep, final TerrainColumns terrain) {
		double surface = terrain.at(keep.x(), keep.z()).surface();
		int rock = TerrainColumns.topBlockOf(surface - terrain.coverAt(keep.x(), keep.z()).depth()) - FOOTING;

		return Stone.of(RockBlocks.of(
				terrain.rocksAt(keep.x(), keep.z()).apply(TerrainColumns.middleOf(rock)),
				terrain.sandstoneAt(keep.x(), keep.z())));
	}

	private static Optional<CastlePlan.Part> partAt(final List<CastlePlan.Part> parts, final int x, final int z) {
		return parts.stream().filter(part -> part.covers(x, z)).findFirst();
	}

	private static Column column(
			final CastlePlan plan, final List<CastlePlan.Part> parts, final CastlePlan.Part part,
			final int x, final int z, final int ground, final int cut, final Stone stone) {
		int top = TerrainColumns.topBlockOf(part.top());

		if (part == plan.keep()) {
			int roof = ROOF_PITCH * (plan.keep().reach() - plan.keep().fromMiddle(x, z) + 1);

			return new Column(x, z, ground, cut, top, roof, stone.corner(), stone.roof(), 0, -1);
		}

		boolean merlon = Math.floorMod(x + z, 2) == 0 && isOnOutside(plan, parts, part, x, z);

		if (part instanceof CastlePlan.Tower tower) {
			boolean corner = Math.abs(x - tower.x()) == tower.reach() && Math.abs(z - tower.z()) == tower.reach();

			return new Column(x, z, ground, cut, top, merlon ? 1 : 0,
					corner ? stone.corner() : stone.wall(), stone.wall(), 0, -1);
		}

		boolean open = plan.gate().opens(x, z);

		return new Column(x, z, ground, cut, top, merlon ? 1 : 0, stone.wall(), stone.wall(),
				open ? TerrainColumns.topBlockOf(plan.gate().floor()) + 1 : 0,
				open ? TerrainColumns.topBlockOf(plan.gate().ceiling()) : -1);
	}

	/** Whether a side of the column looks out of the castle, or out over a tower's edge. */
	private static boolean isOnOutside(
			final CastlePlan plan, final List<CastlePlan.Part> parts, final CastlePlan.Part part,
			final int x, final int z) {
		if (part instanceof CastlePlan.Tower tower) {
			return tower.fromMiddle(x, z) == tower.reach();
		}

		return isOutside(plan, parts, x + 1, z) || isOutside(plan, parts, x - 1, z)
				|| isOutside(plan, parts, x, z + 1) || isOutside(plan, parts, x, z - 1);
	}

	private static boolean isOutside(
			final CastlePlan plan, final List<CastlePlan.Part> parts, final int x, final int z) {
		return !plan.court().contains(x, z) && partAt(parts, x, z).isEmpty();
	}

	/** Makes the chunk and builds its columns. Gives how many of them stand over air. */
	private static CompletableFuture<Integer> built(
			final ServerLevel level, final ChunkPos pos, final List<Column> columns) {
		return CompletableFuture
				.supplyAsync(() -> level.getChunkSource()
						.addTicketAndLoadWithRadius(TicketType.SPAWN_SEARCH, pos, 0), level.getServer())
				.thenCompose(loading -> loading)
				.thenApplyAsync(ignored ->
						(int) columns.stream().filter(column -> !build(level, column)).count(), level.getServer());
	}

	/** Builds one column. False if it ends over air. */
	private static boolean build(final ServerLevel level, final Column column) {
		if (column.isUntouched()) {
			return true;
		}

		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(column.x(), 0, column.z());
		int crown = column.top() + column.roof();

		for (int y = column.cut() + 1; y <= Math.max(crown, column.ground()); y++) {
			boolean open = y >= column.openFrom() && y <= column.openTo();
			level.setBlock(pos.setY(y), open || y > crown ? AIR
					: y > column.top() ? column.crown() : column.body(), QUIETLY);
		}

		clearPlants(level, pos, Math.max(crown, column.ground()) + 1);

		if (!column.isBuilt()) {
			return true;
		}

		int y = column.cut();

		for (int rock = 0; rock < FOOTING && y > DimensionBounds.MIN_Y; y--) {
			rock = RockBlocks.isRock(level.getBlockState(pos.setY(y))) ? rock + 1 : 0;
			level.setBlock(pos, column.body(), QUIETLY);
		}

		return !level.getBlockState(pos.setY(y)).isAir();
	}

	private static void clearPlants(final ServerLevel level, final BlockPos.MutableBlockPos pos, final int from) {
		for (int y = from; y < from + PLANT_HEIGHT; y++) {
			if (!level.getBlockState(pos.setY(y)).isAir()) {
				level.setBlock(pos, AIR, QUIETLY);
			}
		}
	}
}
