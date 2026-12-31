// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.pause;

import com.fury.terramax.Terramax;
import com.fury.terramax.worldgen.GroundAhead;
import com.fury.terramax.worldgen.TerrainColumns;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;

import net.minecraft.core.SectionPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.phys.Vec3;

/**
 * Keeps players safe and still while the land they are about to reach is made.
 *
 * <p>Without it the server's thread would wait for that land itself, and the whole game with it. A
 * player who is held is not ticked, cannot move and cannot be hurt. The rest of the server goes on.
 * In a world of one's own the client pauses the game as well.
 */
public final class SafePause {
	/** Blocks around a place in which land has to be there. A chunk asks for structures ten chunks off. */
	private static final double NEAR = 160.0;

	/** Least reach of the land that is made. The game looks for a portal's exit up to 128 blocks away. */
	private static final double LEAST_REACH = 256.0;

	/** Ticks that a player is taken to keep their course, and how many places on it are looked at. */
	private static final double TICKS_AHEAD = 20.0;
	private static final int LOOKS_AHEAD = 2;

	/** Chunks on each side of a place that a player there touches or is about to. */
	private static final int CHUNKS_TOUCHED = 1;

	private static final long NEWS_MILLIS = 100L;

	private static final List<LandRequest> REQUESTS = new CopyOnWriteArrayList<>();

	private SafePause() {
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(LandWaitPayload.TYPE, LandWaitPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(LandReadyPayload.TYPE, LandReadyPayload.CODEC);
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> REQUESTS.clear());

		// A paused game does not tick its server, so news needs a thread of its own. All of it comes
		// from this one, or a player could be told to wait after being told that the wait is over.
		ScheduledExecutorService news = Executors.newSingleThreadScheduledExecutor(task -> {
			Thread thread = new Thread(task, "terramax-land-news");
			thread.setDaemon(true);

			return thread;
		});
		news.scheduleWithFixedDelay(SafePause::tellAll, NEWS_MILLIS, NEWS_MILLIS, TimeUnit.MILLISECONDS);
	}

	private static void tellAll() {
		for (LandRequest request : REQUESTS) {
			if (request.isDone()) {
				request.release().forEach(player -> tell(player, () -> letGo(player, request.hasFailed())));
			} else {
				LandWaitPayload state = request.state();
				request.held().forEach(player ->
						tell(player, () -> ServerPlayNetworking.send(player.player, state)));
			}
		}

		REQUESTS.removeIf(LandRequest::isForgotten);
	}

	/** Goes on whatever happens: a failure that got out would end the news for every player, for good. */
	private static void tell(final ServerGamePacketListenerImpl player, final Runnable news) {
		try {
			news.run();
		} catch (RuntimeException failure) {
			Terramax.LOGGER.error("Could not tell {} about the land they wait for",
					player.player.getScoreboardName(), failure);
		}
	}

	private static void letGo(final ServerGamePacketListenerImpl player, final boolean failed) {
		ServerPlayNetworking.send(player.player, new LandReadyPayload());

		if (failed) {
			player.player.sendSystemMessage(Component.translatable("terramax.pause.failed"));
		}
	}

	/** Whether a player is held at the moment. */
	public static boolean isHeld(final ServerGamePacketListenerImpl player) {
		return REQUESTS.stream().anyMatch(request -> request.holds(player));
	}

	/** Whether a player is held, or has to be from now on because of where they are or are heading. */
	public static boolean holdsBack(final ServerPlayer player) {
		if (isHeld(player.connection)) {
			return true;
		}

		Vec3 ahead = player.getKnownMovement().scale(TICKS_AHEAD / LOOKS_AHEAD);

		for (int look = 0; look <= LOOKS_AHEAD; look++) {
			double x = player.getX() + ahead.x() * look;
			double z = player.getZ() + ahead.z() * look;

			if (!isLoaded(player.level(), x, z) && isLandMissing(player.level(), x, z, List.of(player))) {
				return true;
			}
		}

		return false;
	}

	private static boolean isLoaded(final ServerLevel level, final double x, final double z) {
		int middleX = SectionPos.blockToSectionCoord(x);
		int middleZ = SectionPos.blockToSectionCoord(z);

		for (int chunkZ = middleZ - CHUNKS_TOUCHED; chunkZ <= middleZ + CHUNKS_TOUCHED; chunkZ++) {
			for (int chunkX = middleX - CHUNKS_TOUCHED; chunkX <= middleX + CHUNKS_TOUCHED; chunkX++) {
				if (level.getChunkSource().getChunkNow(chunkX, chunkZ) == null) {
					return false;
				}
			}
		}

		return true;
	}

	/**
	 * Whether the land of a place has to be made before anybody can go there. If so it is being made
	 * from now on.
	 *
	 * @param players those who want to go there, who are held until it is there
	 */
	public static boolean isLandMissing(
			final ServerLevel level, final double x, final double z, final Collection<ServerPlayer> players) {
		Optional<TerrainColumns> columns = TerrainColumns.of(level);

		if (columns.isEmpty() || columns.get().world().terrain().isReady(x, z, NEAR) || isLoaded(level, x, z)) {
			return false;
		}

		LandRequest request = REQUESTS.stream().filter(known -> known.covers(level, x, z)).findFirst()
				.orElseGet(() -> request(level, columns.get(), x, z));

		for (ServerPlayer player : players) {
			request.hold(player.connection);
		}

		return !request.isDone();
	}

	private static LandRequest request(
			final ServerLevel level, final TerrainColumns columns, final double x, final double z) {
		LandRequest request = new LandRequest(level, columns.world(), x, z,
				Math.max(LEAST_REACH, GroundAhead.viewOf(level.getServer())));
		REQUESTS.add(request);
		request.start();

		return request;
	}
}
