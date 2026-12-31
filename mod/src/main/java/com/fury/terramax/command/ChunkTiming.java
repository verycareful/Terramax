// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.command;

import com.google.common.base.Stopwatch;

import java.util.Locale;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;

/**
 * Times how long a square of new chunks takes to generate.
 *
 * <p>Works in any world, so a Terramax world can be compared with a vanilla one. Chunks that
 * already exist are only loaded, so a square gives a meaningful time once per world.
 */
final class ChunkTiming {
	/** Chunks either side of the middle one. */
	private static final int RADIUS_CHUNKS = 8;

	private static final int CHUNKS_PER_AXIS = 2 * RADIUS_CHUNKS + 1;
	private static final int CHUNKS = CHUNKS_PER_AXIS * CHUNKS_PER_AXIS;

	private static final double NANOS_PER_MILLI = 1.0e6;

	private ChunkTiming() {
	}

	/** Starts the square around a chunk and reports once it is complete. The server keeps ticking. */
	static void start(final CommandSourceStack source, final ChunkPos middle) {
		Stopwatch stopwatch = Stopwatch.createStarted();

		source.getLevel().getChunkSource()
				.addTicketAndLoadWithRadius(TicketType.SPAWN_SEARCH, middle, RADIUS_CHUNKS)
				.whenCompleteAsync((ignored, failure) -> {
					if (failure != null) {
						source.sendFailure(Component.literal("Chunk timing failed: " + failure));
						return;
					}

					double millis = stopwatch.elapsed().toNanos() / NANOS_PER_MILLI;
					source.sendSuccess(() -> Component.literal(String.format(Locale.ROOT,
							"Timed %d chunks around chunk %d %d: %.0f ms, %.2f ms a chunk",
							CHUNKS, middle.x(), middle.z(), millis, millis / CHUNKS)), false);
				}, source.getServer());
	}
}
