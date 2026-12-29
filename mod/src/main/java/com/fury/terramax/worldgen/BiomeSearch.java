// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.world.TerramaxWorld;

import com.mojang.datafixers.util.Pair;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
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
 */
final class BiomeSearch {
	/**
	 * Seconds after which the search is given up. It holds up the server, and a dedicated one ends
	 * itself after 60. Solving the rivers of a new area can take most of that before it can begin.
	 */
	private static final long LONGEST_SECONDS = 15;
	private static final long LONGEST_WITH_RIVERS_SECONDS = 45;

	/** Least blocks between the places looked at. */
	private static final int LEAST_STEP = 64;

	/** Blocks out to which the eroded ground is read. */
	private static final int CLOSE = 1_600;

	/** Blocks around a place that failed its check in which no other is checked. */
	private static final double FAILED_REACH = 400.0;

	private final TerrainColumns columns;
	private final Map<String, Holder<Biome>> biomes;
	private final Predicate<Holder<Biome>> allowed;
	private final List<ColumnPos> failed = new ArrayList<>();

	BiomeSearch(
			final TerrainColumns columns, final Map<String, Holder<Biome>> biomes,
			final Predicate<Holder<Biome>> allowed) {
		this.columns = columns;
		this.biomes = biomes;
		this.allowed = allowed;
	}

	/** Not always the very nearest: erosion can bring the biome to a place that did not look like it. */
	@Nullable Pair<BlockPos, Holder<Biome>> nearest(
			final BlockPos origin, final int radius, final int wantedStep) {
		if (biomes.values().stream().noneMatch(allowed)) {
			return null;
		}

		int step = Math.max(wantedStep, LEAST_STEP);
		long latest = System.nanoTime() + TimeUnit.SECONDS.toNanos(LONGEST_WITH_RIVERS_SECONDS);
		columns.world().drainage().sample(origin.getX(), origin.getZ());
		long deadline = Math.min(latest, System.nanoTime() + TimeUnit.SECONDS.toNanos(LONGEST_SECONDS));

		for (int ring = 0; ring * step <= radius; ring++) {
			boolean close = ring * step <= CLOSE;
			List<ColumnPos> likely = ring(origin, ring, step).parallel()
					.filter(place -> allowed.test(biomes.get(expectedAt(place, close)))).toList();

			for (ColumnPos place : likely) {
				if (System.nanoTime() > deadline) {
					break;
				}

				Holder<Biome> found = isNearFailed(place) ? null : check(place);

				if (found != null) {
					int top = TerrainColumns.topBlockOf(columns.at(place.x(), place.z()).surface());
					return Pair.of(new BlockPos(place.x(), top, place.z()), found);
				}
			}

			if (System.nanoTime() > deadline) {
				Terramax.LOGGER.warn("Gave up looking for a biome {} blocks out", ring * step);
				return null;
			}
		}

		return null;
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

	private String expectedAt(final ColumnPos place, final boolean close) {
		TerramaxWorld world = columns.world();
		int x = place.x();
		int z = place.z();

		if (world.terrain().isKept(x, z)) {
			return columns.biomeAt(x, z).biome();
		}

		return (close
				? world.biomes().at(x, z, world.roughTerrain().columnAt(x, z), world.roughTerrain())
				: world.biomes().unerodedAt(x, z, world.terrain().unerodedColumnAt(x, z)))
				.biome();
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
