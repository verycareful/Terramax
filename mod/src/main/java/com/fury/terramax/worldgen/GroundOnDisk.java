package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.erosion.WindowFiles;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLevelEvents;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Keeps eroded ground in the folder of its dimension, so that a restart does not erode it again.
 *
 * <p>The files only save time. Deleting them at any moment is safe.
 */
public final class GroundOnDisk {
	/** Below the dimension's folder. */
	private static final Path FOLDER = Path.of("terramax", "windows");

	/** Used on the server thread alone. */
	private final Map<ServerLevel, WindowFiles> open = new HashMap<>();

	private GroundOnDisk() {
	}

	public static void register() {
		GroundOnDisk ground = new GroundOnDisk();
		ServerLevelEvents.LOAD.register((server, level) ->
				TerrainColumns.of(level).ifPresent(columns -> ground.open(level, columns)));
		ServerLevelEvents.UNLOAD.register((server, level) -> ground.close(level));
	}

	private void open(final ServerLevel level, final TerrainColumns columns) {
		Path world = level.getServer().getWorldPath(LevelResource.ROOT);
		Path folder = DimensionType.getStorageFolder(level.dimension(), world).resolve(FOLDER).normalize();

		try {
			open.put(level, columns.world().keepGroundIn(folder, Terramax.LOGGER::warn));
		} catch (IOException failure) {
			Terramax.LOGGER.warn("Eroded ground is not kept in {}", folder, failure);
		}
	}

	/** Nothing may be written once a world is closed: its folder may be deleted right after. */
	private void close(final ServerLevel level) {
		WindowFiles files = open.remove(level);

		if (files != null) {
			files.close();
		}
	}
}
