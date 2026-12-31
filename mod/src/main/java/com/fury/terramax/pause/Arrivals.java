// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.pause;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.PortalProcessor;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Portal;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.LevelData;

import org.jspecify.annotations.Nullable;

/**
 * Whether portals and respawns lead to land that has yet to be made.
 *
 * <p>The game looks for the exit of a portal and for a bed on the server's thread, before anybody is
 * moved there, so this has to be asked first.
 */
public final class Arrivals {
	private Arrivals() {
	}

	/**
	 * Whether an entity has to wait in a portal. Players it is or carries are held.
	 *
	 * @param from the level the portal is in
	 */
	public static boolean mustWait(final ServerLevel from, final Entity traveller, final PortalProcessor portal) {
		List<ServerPlayer> players = traveller.getSelfAndPassengers()
				.filter(ServerPlayer.class::isInstance).map(ServerPlayer.class::cast).toList();

		if (from.dimension() == Level.NETHER && leadsThrough(portal, Blocks.NETHER_PORTAL)) {
			ServerLevel to = from.getServer().getLevel(Level.OVERWORLD);

			if (to == null) {
				return false;
			}

			double scale = DimensionType.getTeleportationScale(from.dimensionType(), to.dimensionType());
			BlockPos exit = to.getWorldBorder().clampToBounds(
					traveller.getX() * scale, traveller.getY(), traveller.getZ() * scale);

			return SafePause.isLandMissing(to, exit.getX(), exit.getZ(), players);
		}

		if (from.dimension() == Level.END && leadsThrough(portal, Blocks.END_PORTAL)) {
			return isLandMissing(from, respawnOf(from, traveller), players);
		}

		return false;
	}

	private static boolean leadsThrough(final PortalProcessor portal, final Block block) {
		return block instanceof Portal kind && portal.isSamePortal(kind);
	}

	/** Whether a player who wants to respawn has to wait. */
	public static boolean mustWaitToRespawn(final ServerPlayer player) {
		return isLandMissing(player.level(), respawnOf(player.level(), player), List.of(player));
	}

	private static LevelData.RespawnData respawnOf(final ServerLevel level, final Entity entity) {
		ServerPlayer.@Nullable RespawnConfig own =
				entity instanceof ServerPlayer player ? player.getRespawnConfig() : null;

		return own == null ? level.getServer().getRespawnData() : own.respawnData();
	}

	private static boolean isLandMissing(
			final ServerLevel from, final LevelData.RespawnData place, final List<ServerPlayer> players) {
		ServerLevel to = from.getServer().getLevel(place.dimension());

		return to != null && SafePause.isLandMissing(to, place.pos().getX(), place.pos().getZ(), players);
	}
}
