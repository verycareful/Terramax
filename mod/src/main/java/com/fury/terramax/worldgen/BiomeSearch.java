// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.world.TerramaxWorld;

import com.mojang.datafixers.util.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ColumnPos;
import net.minecraft.world.level.biome.Biome;

import org.jspecify.annotations.Nullable;

/**
 * Looks for a biome over a wide area, ring by ring.
 *
 * <p>Where somebody has been, the finished ground is kept and answers at once. Solving it for the
 * rest of the area would take minutes, so there coarser ground tells where to look, and only such
 * places are checked on the finished ground: close by, ground eroded on the coarsest grid, which
 * has the valleys, and farther out the ground before erosion.
 *
 * <p>The search runs on a thread of its own. Checking one place can take as long as solving new
 * ground does, and the server must be able to go on without the answer.
 */
public final class BiomeSearch {
	/** Seconds after which no further place is looked at, counted from when the rivers around are solved. */
	private static final long LONGEST_SECONDS = 15;

	/**
	 * Seconds that the server waits for an answer, whatever the search is in the middle of. A
	 * dedicated server ends itself when it is held up for 60.
	 */
	private static final long LONGEST_WAIT_SECONDS = 45;

	/** Least blocks between the places looked at. */
	private static final int LEAST_STEP = 64;

	/** Blocks out to which the eroded ground is read. */
	static final int CLOSE = 1_600;

	/** Blocks around a place that failed its check in which no other is checked. */
	private static final double FAILED_REACH = 400.0;

	private final TerrainColumns columns;
	private final Map<String, Holder<Biome>> biomes;
	private final Predicate<Holder<Biome>> allowed;
	private final List<ColumnPos> failed = new ArrayList<>();

	/** Blocks out to which every place has been looked at. */
	private volatile int reached;

	/** Set once nobody waits for the answer any more. */
	private volatile boolean abandoned;

	/**
	 * What a search came to.
	 *
	 * @param found    the biome and its place, or null if it was not found
	 * @param complete whether the whole radius was searched, so that nothing found means there is none
	 * @param reached  blocks out to which every place has been looked at
	 */
	public record Result(@Nullable Pair<BlockPos, Holder<Biome>> found, boolean complete, int reached) {
	}

	BiomeSearch(
			final TerrainColumns columns, final Map<String, Holder<Biome>> biomes,
			final Predicate<Holder<Biome>> allowed) {
		this.columns = columns;
		this.biomes = biomes;
		this.allowed = allowed;
	}

	/** Not always the very nearest: erosion can bring the biome to a place that did not look like it. */
	Result nearest(final BlockPos origin, final int radius, final int wantedStep) {
		if (biomes.values().stream().noneMatch(allowed)) {
			return new Result(null, true, radius);
		}

		CompletableFuture<Result> answer = new CompletableFuture<>();
		Thread searcher = new Thread(() -> {
			try {
				answer.complete(search(origin, radius, Math.max(wantedStep, LEAST_STEP)));
			} catch (Throwable failure) {
				answer.completeExceptionally(failure);
			}
		}, "terramax-biome-search");
		searcher.setDaemon(true);
		searcher.start();

		return await(answer);
	}

	private Result await(final CompletableFuture<Result> answer) {
		try {
			return answer.get(LONGEST_WAIT_SECONDS, TimeUnit.SECONDS);
		} catch (TimeoutException late) {
			return givenUp();
		} catch (InterruptedException stopped) {
			Thread.currentThread().interrupt();

			return givenUp();
		} catch (ExecutionException failure) {
			throw new IllegalStateException("The search for a biome failed", failure.getCause());
		} finally {
			abandoned = true;
		}
	}

	private Result givenUp() {
		// A search nobody waits for any more has been reported already.
		if (!abandoned) {
			Terramax.LOGGER.warn("Gave up looking for a biome {} blocks out", reached);
		}

		return new Result(null, false, reached);
	}

	private Result search(final BlockPos origin, final int radius, final int step) {
		columns.world().drainage().sample(origin.getX(), origin.getZ());
		long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(LONGEST_SECONDS);

		for (int ring = 0; ring * step <= radius; ring++) {
			boolean close = ring * step <= CLOSE;
			List<ColumnPos> likely = ring(origin, ring, step).parallel()
					.filter(place -> allowed.test(expectedAt(columns, biomes, place, close))).toList();

			for (ColumnPos place : likely) {
				if (isOver(deadline)) {
					return givenUp();
				}

				Holder<Biome> found = isNearFailed(place) ? null : check(place);

				if (found != null) {
					int top = TerrainColumns.topBlockOf(columns.at(place.x(), place.z()).surface());

					return new Result(Pair.of(new BlockPos(place.x(), top, place.z()), found), true, reached);
				}
			}

			reached = ring * step;

			if (isOver(deadline)) {
				return givenUp();
			}
		}

		return new Result(null, true, radius);
	}

	private boolean isOver(final long deadline) {
		return abandoned || System.nanoTime() - deadline > 0L;
	}

	/** The biome of the finished ground if it is one looked for, else null. */
	private @Nullable Holder<Biome> check(final ColumnPos place) {
		Holder<Biome> found = biomes.get(columns.biomeAt(place.x(), place.z()).biome());

		if (allowed.test(found)) {
			return found;
		}

		failed.add(place);

		return null;
	}

	/**
	 * The biome of a place, from coarser ground where the finished ground is not kept.
	 *
	 * @param close whether to erode that ground roughly, which takes longer and is nearer the truth
	 */
	static Holder<Biome> expectedAt(
			final TerrainColumns columns, final Map<String, Holder<Biome>> biomes, final ColumnPos place,
			final boolean close) {
		TerramaxWorld world = columns.world();
		int x = place.x();
		int z = place.z();

		if (world.terrain().isKept(x, z)) {
			return biomes.get(columns.biomeAt(x, z).biome());
		}

		return biomes.get((close
				? world.biomes().at(x, z, world.roughTerrain().columnAt(x, z), world.roughTerrain())
				: world.biomes().unerodedAt(x, z, world.terrain().unerodedColumnAt(x, z)))
				.biome());
	}

	private boolean isNearFailed(final ColumnPos place) {
		return failed.stream().anyMatch(other ->
				Math.hypot(other.x() - place.x(), other.z() - place.z()) < FAILED_REACH);
	}

	/** The places on the edge of a square around the origin. */
	private static Stream<ColumnPos> ring(final BlockPos origin, final int ring, final int step) {
		if (ring == 0) {
			return Stream.of(new ColumnPos(origin.getX(), origin.getZ()));
		}

		return IntStream.range(-ring, ring).boxed().flatMap(along -> Stream.of(
				offset(origin, along, -ring, step), offset(origin, ring, along, step),
				offset(origin, -along, ring, step), offset(origin, -ring, -along, step)));
	}

	private static ColumnPos offset(final BlockPos origin, final int east, final int south, final int step) {
		return new ColumnPos(origin.getX() + east * step, origin.getZ() + south * step);
	}
}
