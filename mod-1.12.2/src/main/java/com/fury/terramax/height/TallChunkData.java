// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * Chunks on their way from the server to a player. The game's packet says in the 32 bits of one
 * number which sections it holds. For a tall world the packet stays the same, but its data starts
 * with 128 bits that say so, and the number means nothing.
 */
public final class TallChunkData {
	/** What the game asks for when it wants a whole chunk. */
	private static final int WHOLE_CHUNK = 0xFFFF;
	private static final int EVERY_SECTION = -1;
	private static final int HEADER_BYTES = 2 * Long.BYTES;

	private TallChunkData() {
	}

	/**
	 * The sections to look at. The game tests them with {@code filter & 1 << section}, where Java takes
	 * the section modulo 32. A part of a chunk may so hold a section too many, but never one too few.
	 */
	public static int filter(int filter, Chunk chunk) {
		return isTall(chunk.getWorld()) && filter == WHOLE_CHUNK ? EVERY_SECTION : filter;
	}

	public static int sizeWithHeader(int size, Chunk chunk) {
		return isTall(chunk.getWorld()) ? size + HEADER_BYTES : size;
	}

	public static int write(SPacketChunkData packet, PacketBuffer data, Chunk chunk, boolean skyLight, int filter) {
		int wanted = filter(filter, chunk);
		if (isTall(chunk.getWorld())) {
			long lower = 0;
			long upper = 0;
			ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
			for (int i = 0; i < sections.length; i++) {
				boolean sent = sections[i] != Chunk.NULL_BLOCK_STORAGE
						&& (!packet.isFullChunk() || !sections[i].isEmpty()) && (wanted & 1 << i) != 0;
				if (sent && i < Long.SIZE) {
					lower |= 1L << i;
				} else if (sent) {
					upper |= 1L << i - Long.SIZE;
				}
			}
			data.writeLong(lower);
			data.writeLong(upper);
		}
		return packet.extractChunkData(data, chunk, skyLight, wanted);
	}

	/** Reads what {@link #write} put in front of the sections. */
	public static PacketBuffer open(PacketBuffer data, Chunk chunk) {
		return isTall(chunk.getWorld()) ? new Sections(data, data.readLong(), data.readLong()) : data;
	}

	/** Leaves the choice of sections to {@link #bit}. */
	public static int available(int available, PacketBuffer data) {
		return data instanceof Sections ? EVERY_SECTION : available;
	}

	/** Stands for {@code one << section}, which the game tests against the sections that are there. */
	public static int bit(int one, int section, PacketBuffer data) {
		return data instanceof Sections ? ((Sections) data).holds(section) : one << section;
	}

	private static boolean isTall(World world) {
		return Heights.of(world) != Heights.VANILLA;
	}

	private static final class Sections extends PacketBuffer {
		private final long lower;
		private final long upper;

		Sections(PacketBuffer data, long lower, long upper) {
			super(data);
			this.lower = lower;
			this.upper = upper;
		}

		int holds(int section) {
			return (int) ((section < Long.SIZE ? lower >>> section : upper >>> section - Long.SIZE) & 1L);
		}
	}
}
