// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.debug;

import com.fury.terramax.Terramax;
import com.fury.terramax.worldgen.TerrainColumns;

import java.lang.ref.WeakReference;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;

import org.jspecify.annotations.Nullable;

/**
 * A section of the F3 screen with what the terrain knows about the player's place.
 *
 * <p>Only where the game runs the world itself: a server does not send its terrain. A thread of
 * its own reads the terrain, since ground that is not solved yet takes seconds, and the last
 * report stays up meanwhile.
 */
public final class PlaceDebugEntry implements DebugScreenEntry {
	private static final Identifier ID = Identifier.fromNamespaceAndPath(Terramax.MOD_ID, "place");

	private final ExecutorService reader = Executors.newSingleThreadExecutor(task -> {
		Thread thread = new Thread(task, "terramax-debug-screen");
		thread.setDaemon(true);

		return thread;
	});

	/** The place last asked about. Weak, so that a closed world can be forgotten. */
	private WeakReference<ServerLevel> askedLevel = new WeakReference<>(null);
	private @Nullable BlockPos askedPos;

	private volatile boolean reading;
	private volatile List<String> lines = List.of();

	private PlaceDebugEntry() {
	}

	public static void register() {
		DebugScreenEntries.register(ID, new PlaceDebugEntry());
	}

	@Override
	public void display(
			final DebugScreenDisplayer displayer, final @Nullable Level serverOrClientLevel,
			final @Nullable LevelChunk clientChunk, final @Nullable LevelChunk serverChunk) {
		Entity entity = Minecraft.getInstance().getCameraEntity();

		if (entity == null || !(serverOrClientLevel instanceof ServerLevel level)) {
			return;
		}

		BlockPos feet = entity.blockPosition();

		if (!reading && (askedLevel.get() != level || !feet.equals(askedPos))) {
			ask(level, feet);
		}

		if (!lines.isEmpty()) {
			displayer.addToGroup(ID, "Biome: " + level.getBiome(feet).getRegisteredName());
			displayer.addToGroup(ID, lines);
		}
	}

	private void ask(final ServerLevel level, final BlockPos feet) {
		if (askedLevel.get() != level) {
			askedLevel = new WeakReference<>(level);
			lines = List.of();
		}

		askedPos = feet;
		TerrainColumns.of(level).ifPresent(columns -> {
			reading = true;
			reader.execute(() -> read(columns, feet));
		});
	}

	private void read(final TerrainColumns columns, final BlockPos feet) {
		try {
			lines = PlaceReport.of(columns, feet);
		} catch (RuntimeException failure) {
			Terramax.LOGGER.error("Could not describe the terrain at {}", feet, failure);
			lines = List.of("Terramax: could not read this place, see the log");
		} finally {
			reading = false;
		}
	}
}
