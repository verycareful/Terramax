// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import it.unimi.dsi.fastutil.ints.IntIterator;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.ints.IntSet;

import net.minecraft.block.state.IBlockState;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.network.play.server.SPacketUpdateTileEntity;
import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.common.ForgeModContainer;

/**
 * The blocks that changed in a chunk since players last heard of it. The game notes each with 8 bits
 * for its height, in its list and in the packet for several blocks. A tall world has a list of its
 * own, and sends a packet for each block, whose position has bits enough.
 */
public final class TallChanges {
	private static final int CHUNK_BITS = 4;
	private static final int IN_CHUNK = Heights.SECTION - 1;

	private TallChanges() {
	}

	/** @return whether the change was noted here, so that the game must not note it too */
	public static boolean note(PlayerChunkMapEntry entry, PlayerChunkMap map, int x, int y, int z) {
		if (!isTall(entry)) {
			return false;
		}
		if (entry.isSentToPlayers()) {
			IntSet changes = changesOf(entry);
			if (changes.isEmpty()) {
				map.entryChanged(entry);
			}
			changes.add((y << CHUNK_BITS | z) << CHUNK_BITS | x);
		}
		return true;
	}

	/** @return whether the chunk is in a tall world, so that the game has nothing to send for it */
	public static boolean send(PlayerChunkMapEntry entry) {
		if (!isTall(entry)) {
			return false;
		}
		IntSet changes = changesOf(entry);
		if (entry.isSentToPlayers() && !changes.isEmpty()) {
			if (changes.size() < ForgeModContainer.clumpingThreshold) {
				sendEach(entry, changes);
			} else {
				entry.sendPacket(new SPacketChunkData(entry.getChunk(), sectionsWith(changes)));
			}
		}
		changes.clear();
		return true;
	}

	private static void sendEach(PlayerChunkMapEntry entry, IntSet changes) {
		Chunk chunk = entry.getChunk();
		for (IntIterator i = changes.iterator(); i.hasNext();) {
			int change = i.nextInt();
			BlockPos pos = new BlockPos((chunk.x << CHUNK_BITS) + (change & IN_CHUNK), heightOf(change),
					(chunk.z << CHUNK_BITS) + (change >> CHUNK_BITS & IN_CHUNK));
			entry.sendPacket(new SPacketBlockChange(chunk.getWorld(), pos));

			IBlockState state = chunk.getBlockState(pos);
			TileEntity tile = state.getBlock().hasTileEntity(state) ? chunk.getWorld().getTileEntity(pos) : null;
			SPacketUpdateTileEntity update = tile == null ? null : tile.getUpdatePacket();
			if (update != null) {
				entry.sendPacket(update);
			}
		}
	}

	/** Modulo 32, as {@link TallChunkData#filter} has it. */
	private static int sectionsWith(IntSet changes) {
		int sections = 0;
		for (IntIterator i = changes.iterator(); i.hasNext();) {
			sections |= 1 << heightOf(i.nextInt()) / Heights.SECTION;
		}
		return sections;
	}

	private static int heightOf(int change) {
		return change >> 2 * CHUNK_BITS;
	}

	private static boolean isTall(PlayerChunkMapEntry entry) {
		return entry.getChunk() != null && Heights.of(entry.getChunk().getWorld()) != Heights.VANILLA;
	}

	private static IntSet changesOf(PlayerChunkMapEntry entry) {
		ChangeList list = (ChangeList) entry;
		if (list.terramax$changes() == null) {
			list.terramax$changes(new IntOpenHashSet());
		}
		return list.terramax$changes();
	}
}
