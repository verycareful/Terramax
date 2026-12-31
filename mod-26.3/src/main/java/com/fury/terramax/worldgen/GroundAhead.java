// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.erosion.Traveller;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;

/**
 * Has the ground in front of players solved before their chunks need it.
 *
 * <p>Speed is measured from where a player was a second ago, so it covers every way of moving.
 */
public final class GroundAhead {
	private static final int TICKS_BETWEEN_LOOKS = 20;

	/** Chunks shaped beyond the ones a player sees, because finished chunks need neighbours. */
	private static final int CHUNKS_BEYOND_VIEW = 4;

	/** Blocks a second. A player who covered more was teleported and has no course to follow. */
	private static final double FASTEST_TRAVEL = 200.0;

	/** Puts what players in the Nether may need after everything that players in the overworld do. */
	private static final double SECONDS_TO_PORTAL = 120.0;

	private static final double NANOS_PER_SECOND = 1.0e9;

	private Map<UUID, Sighting> lastSeen = Map.of();

	private record Sighting(ResourceKey<Level> level, double x, double z, long nanos) {
	}

	private GroundAhead() {
	}

	public static void register() {
		GroundAhead ahead = new GroundAhead();
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % TICKS_BETWEEN_LOOKS == 0) {
				ahead.look(server);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPING.register(ahead::stop);
	}

	/** Blocks from a player to each side in which ground is needed. */
	public static double viewOf(final MinecraftServer server) {
		return SectionPos.sectionToBlockCoord(server.getPlayerList().getViewDistance() + CHUNKS_BEYOND_VIEW);
	}

	private void look(final MinecraftServer server) {
		double view = viewOf(server);
		Map<UUID, Sighting> seen = new HashMap<>();

		for (ServerLevel level : server.getAllLevels()) {
			TerrainColumns.of(level).ifPresent(columns -> columns.world().terrain().prepareFor(
					Stream.concat(level.players().stream().map(player -> follow(player, level, view, seen)),
							comingTo(level, view)).toList()));
		}

		lastSeen = seen;
	}

	/** Players in the Nether, at the place a portal beside them would lead to. */
	private static Stream<Traveller> comingTo(final ServerLevel level, final double view) {
		ServerLevel nether = level.getServer().getLevel(Level.NETHER);

		if (nether == null || level.dimension() != Level.OVERWORLD) {
			return Stream.empty();
		}

		double scale = DimensionType.getTeleportationScale(nether.dimensionType(), level.dimensionType());

		return nether.players().stream().map(player -> {
			BlockPos exit = level.getWorldBorder().clampToBounds(
					player.getX() * scale, player.getY(), player.getZ() * scale);

			return new Traveller(exit.getX(), exit.getZ(), 0.0, 0.0, view, SECONDS_TO_PORTAL);
		});
	}

	private void stop(final MinecraftServer server) {
		for (ServerLevel level : server.getAllLevels()) {
			TerrainColumns.of(level).ifPresent(columns -> {
				columns.world().terrain().leave();
				columns.world().roughTerrain().leave();
			});
		}

		lastSeen = Map.of();
	}

	private Traveller follow(
			final ServerPlayer player, final ServerLevel level, final double view,
			final Map<UUID, Sighting> seen) {
		Sighting now = new Sighting(
				level.dimension(), player.getX(), player.getZ(), System.nanoTime());
		Sighting before = lastSeen.get(player.getUUID());
		seen.put(player.getUUID(), now);

		if (before == null || before.level() != now.level()) {
			return new Traveller(now.x(), now.z(), 0.0, 0.0, view);
		}

		double seconds = (now.nanos() - before.nanos()) / NANOS_PER_SECOND;
		double velocityX = (now.x() - before.x()) / seconds;
		double velocityZ = (now.z() - before.z()) / seconds;

		return Math.hypot(velocityX, velocityZ) > FASTEST_TRAVEL
				? new Traveller(now.x(), now.z(), 0.0, 0.0, view)
				: new Traveller(now.x(), now.z(), velocityX, velocityZ, view);
	}
}
