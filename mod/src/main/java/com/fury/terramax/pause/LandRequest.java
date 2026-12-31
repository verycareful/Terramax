// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.pause;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.world.TerramaxWorld;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.status.ChunkStatus;

/** Land around one place that is made on a thread of its own, and the players who are held until it is there. */
final class LandRequest {
	/** Chunks on each side of the place that have to be on disk for its land to need no solving. */
	private static final int CHUNKS_KNOWN = 2;

	/** How long what became of a request counts for the place. */
	private static final long REMEMBERED_NANOS = TimeUnit.SECONDS.toNanos(60);

	private final ServerLevel level;
	private final TerramaxWorld world;
	private final double x;
	private final double z;
	private final double reach;

	/** Joined and read under this lock where it matters whether the land is there yet. */
	private final Set<ServerGamePacketListenerImpl> held = ConcurrentHashMap.newKeySet();

	/** Blocks from the place to each side that this request speaks for. */
	private volatile double settled;
	private volatile boolean done;
	private volatile boolean failed;
	private volatile long endedAt;

	/** @param reach blocks from the place to each side that are made */
	LandRequest(final ServerLevel level, final TerramaxWorld world, final double x, final double z, final double reach) {
		this.level = level;
		this.world = world;
		this.x = x;
		this.z = z;
		this.reach = reach;
		this.settled = reach / 2.0;
	}

	void start() {
		Thread maker = new Thread(this::make, "terramax-land-request");
		maker.setDaemon(true);
		maker.start();
	}

	private void make() {
		world.watch().open();

		try {
			if (isOnDisk()) {
				settled = SectionPos.sectionToBlockCoord(CHUNKS_KNOWN);
			} else {
				world.solveAround(x, z, reach);
			}
		} catch (Throwable failure) {
			// Whatever went wrong, nobody may be held for good.
			Terramax.LOGGER.error("The land around {} {} could not be made", x, z, failure);
			failed = true;
		} finally {
			endedAt = System.nanoTime();

			synchronized (this) {
				done = true;
			}

			world.watch().close();
		}
	}

	/** Whether the chunks of the place are finished on disk, whose ground may not be kept any more. */
	private boolean isOnDisk() {
		return ChunkPos.rangeClosed(ChunkPos.containing(BlockPos.containing(x, 0.0, z)), CHUNKS_KNOWN)
				.allMatch(chunk -> level.getChunkSource().chunkMap.read(chunk).join()
						.filter(LandRequest::isFull).isPresent());
	}

	private static boolean isFull(final CompoundTag chunk) {
		return chunk.read("Status", ChunkStatus.CODEC).filter(status -> status == ChunkStatus.FULL).isPresent();
	}

	/** Whether what becomes of this request tells if somebody can go to a place. */
	boolean covers(final ServerLevel at, final double toX, final double toZ) {
		return at == level && Math.abs(toX - x) <= settled && Math.abs(toZ - z) <= settled;
	}

	/** Holds a player until the land is there. False if it is there already. */
	synchronized boolean hold(final ServerGamePacketListenerImpl player) {
		return !done && (held.contains(player) || held.add(player));
	}

	boolean holds(final ServerGamePacketListenerImpl player) {
		return !done && held.contains(player);
	}

	/** Players held at the moment, or who were when the land was done. */
	List<ServerGamePacketListenerImpl> held() {
		return List.copyOf(held);
	}

	/** Lets everybody go once the land is there, and gives those who were held. */
	synchronized List<ServerGamePacketListenerImpl> release() {
		List<ServerGamePacketListenerImpl> free = held();
		held.clear();

		return free;
	}

	boolean isDone() {
		return done;
	}

	boolean hasFailed() {
		return failed;
	}

	/** Whether it is over for so long that the place is judged anew. */
	boolean isForgotten() {
		return done && held.isEmpty() && System.nanoTime() - endedAt > REMEMBERED_NANOS;
	}

	LandWaitPayload state() {
		return new LandWaitPayload(x, z, world.watch().now());
	}
}
