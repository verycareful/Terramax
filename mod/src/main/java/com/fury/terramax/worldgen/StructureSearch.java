// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;

import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.Util;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.Structure;

import org.jspecify.annotations.Nullable;

/**
 * Keeps the game's search for a structure off ground that is not solved yet.
 *
 * <p>The game goes through the places where a structure may stand and checks each on finished
 * ground, on the server's thread. Here coarse ground rules most places out first, and the ground of
 * the others is solved before the game looks at them. All of that happens on a thread of its own,
 * which the server waits for only until the deadline.
 */
public final class StructureSearch implements AutoCloseable {
	/**
	 * Seconds the server may be behind, after which every place is turned down. A dedicated server
	 * ends itself at 60, and it counts all searches of a tick together, and the lag of those before.
	 */
	private static final long LONGEST_SECONDS = 45;

	/** Blocks around the middle of a chunk that its structures may ask about. */
	private static final double REACH = 160.0;

	/** From the corner of a biome cell to its middle. */
	private static final int CELL_CENTRE = QuartPos.SIZE / 2;

	/** The search this thread is in. The game checks a place in a static method, which is told of none. */
	private static final ThreadLocal<@Nullable StructureSearch> CURRENT = new ThreadLocal<>();

	private final TerrainColumns columns;
	private final TerramaxBiomeSource source;
	private final BlockPos origin;
	private final long deadline;
	private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "terramax-structure-search");
		thread.setDaemon(true);

		return thread;
	});

	private boolean givenUp;

	/** @param deadline when to give up, on the clock of {@link Util#getNanos} */
	StructureSearch(
			final TerrainColumns columns, final TerramaxBiomeSource source, final BlockPos origin, final long deadline) {
		this.columns = columns;
		this.source = source;
		this.origin = origin;
		this.deadline = deadline;
	}

	/** Begins a search on this thread, or gives null if the level is not a Terramax world. */
	public static @Nullable StructureSearch open(final ServerLevel level, final BlockPos origin) {
		Optional<TerrainColumns> columns = TerrainColumns.of(level);

		if (columns.isEmpty() || !(level.getChunkSource().getGenerator().getBiomeSource()
				instanceof TerramaxBiomeSource source)) {
			return null;
		}

		long behindSince = Math.min(Util.getNanos(), level.getServer().getNextTickTime());
		StructureSearch search = new StructureSearch(
				columns.get(), source, origin, behindSince + TimeUnit.SECONDS.toNanos(LONGEST_SECONDS));
		CURRENT.set(search);

		return search;
	}

	/** The search this thread is in, or null outside one. */
	public static @Nullable StructureSearch current() {
		return CURRENT.get();
	}

	/** Ends the search. Ground it was still waiting for is solved to the end and kept. */
	@Override
	public void close() {
		CURRENT.remove();
		worker.shutdown();
	}

	/** Whether the time ran out, so that a structure not found may still be there. */
	public boolean isGivenUp() {
		return givenUp;
	}

	/** Whether the game should check for a structure in a chunk. If so, the ground there is solved. */
	public boolean mayStandAt(final Structure structure, final ChunkPos chunk) {
		if (givenUp) {
			return false;
		}

		Future<Boolean> answer = worker.submit(() -> prepare(structure, chunk));

		try {
			return answer.get(deadline - Util.getNanos(), TimeUnit.NANOSECONDS);
		} catch (TimeoutException late) {
			giveUp(chunk);

			return false;
		} catch (InterruptedException stopped) {
			Thread.currentThread().interrupt();
			giveUp(chunk);

			return false;
		} catch (ExecutionException failure) {
			throw new IllegalStateException("The search for a structure failed", failure.getCause());
		}
	}

	private void giveUp(final ChunkPos chunk) {
		givenUp = true;
		Terramax.LOGGER.warn("Gave up looking for a structure {} blocks out", distanceTo(chunk));
	}

	private boolean prepare(final Structure structure, final ChunkPos chunk) {
		int x = chunk.getMiddleBlockX();
		int z = chunk.getMiddleBlockZ();

		if (columns.world().terrain().isReady(x, z, REACH)) {
			return true;
		}

		if (!isLikely(structure, middleOfCell(x), middleOfCell(z))) {
			return false;
		}

		columns.world().terrain().solveAround(x, z, REACH);

		return true;
	}

	/** Uneroded ground shows every biome but beaches. Eroding it roughly takes as long as the whole search may. */
	private boolean isLikely(final Structure structure, final int x, final int z) {
		if (structure.biomes().contains(
				BiomeSearch.expectedAt(columns, source.biomesByName(), new ColumnPos(x, z), false))) {
			return true;
		}

		return structure.biomes().stream().anyMatch(biome -> biome.is(BiomeTags.IS_BEACH))
				&& !columns.world().terrain().isKept(x, z)
				&& columns.world().biomes().mayHaveBeach(x, z);
	}

	/** Blocks along the longer axis, as the game searches in squares. */
	private int distanceTo(final ChunkPos chunk) {
		return Math.max(Math.abs(chunk.getMiddleBlockX() - origin.getX()),
				Math.abs(chunk.getMiddleBlockZ() - origin.getZ()));
	}

	/** Where the biome of a block is decided. */
	private static int middleOfCell(final int block) {
		return QuartPos.toBlock(QuartPos.fromBlock(block)) + CELL_CENTRE;
	}
}
