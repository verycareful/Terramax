// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import com.fury.terramax.core.world.SpawnSearch;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.worldgen.TerrainColumns;

import java.util.Optional;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.Level;

import org.jspecify.annotations.Nullable;

/**
 * The world this game is loading for itself, for the loading screen to look at. There is none while
 * the game joins a server, which does not send its terrain.
 */
public final class LandInMaking {
	/** Whether a loading screen is up. Read by the server's thread. */
	private static volatile boolean shown;

	/** Written by the server's thread. */
	private static volatile @Nullable TerrainColumns making;

	private LandInMaking() {
	}

	public static void register() {
		ServerLevelEvents.LOAD.register((server, level) -> {
			if (shown && level.dimension() == Level.OVERWORLD) {
				TerrainColumns.of(level).ifPresent(columns -> {
					columns.world().watch().open();
					making = columns;
				});
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> forget());
	}

	/** Call before the world's server starts. */
	static void watch() {
		shown = true;
	}

	static void forget() {
		shown = false;
		TerrainColumns last = making;
		making = null;

		if (last != null) {
			last.world().watch().close();
		}
	}

	/** The world this game runs itself, loaded or not, or empty on a server of somebody else's. */
	static Optional<TerramaxWorld> ownWorld() {
		return Optional.ofNullable(Minecraft.getInstance().getSingleplayerServer())
				.map(server -> server.getLevel(Level.OVERWORLD))
				.flatMap(TerrainColumns::of).map(TerrainColumns::world);
	}

	static Optional<TerramaxWorld> world() {
		return Optional.ofNullable(making).map(TerrainColumns::world);
	}

	/** Where its player starts, once that is known. Empty for a world that had a start already. */
	static Optional<SpawnSearch.Spawn> start() {
		return Optional.ofNullable(making).flatMap(TerrainColumns::start);
	}
}
