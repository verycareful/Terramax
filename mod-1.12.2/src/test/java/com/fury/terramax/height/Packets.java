// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;

import net.minecraft.network.Packet;
import net.minecraft.network.PacketBuffer;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.server.management.PlayerChunkMap;
import net.minecraft.server.management.PlayerChunkMapEntry;
import net.minecraft.world.chunk.Chunk;
import net.minecraftforge.fml.relauncher.ReflectionHelper;

import sun.misc.Unsafe;

/** The way from a server to a player, without either. */
final class Packets {
	private Packets() {
	}

	static byte[] bytes(Packet<?> packet) {
		ByteBuf bytes = Unpooled.buffer();
		try {
			packet.writePacketData(new PacketBuffer(bytes));
		} catch (IOException e) {
			throw new AssertionError(e);
		}
		byte[] result = new byte[bytes.readableBytes()];
		bytes.readBytes(result);
		return result;
	}

	static void receive(Chunk chunk, SPacketChunkData sent) throws IOException {
		SPacketChunkData packet = new SPacketChunkData();
		packet.readPacketData(new PacketBuffer(Unpooled.wrappedBuffer(bytes(sent))));
		PacketBuffer data = packet.getReadBuffer();
		chunk.read(data, packet.getExtractedSize(), packet.isFullChunk());
		if (data.readableBytes() != 0 && packet.isFullChunk()) {
			throw new AssertionError(data.readableBytes() + " bytes of a chunk were left over");
		}
	}

	/** A chunk that players watch. The game makes one only on a server, so this one skips the constructors. */
	static Watched watch(Chunk chunk) throws Exception {
		Field field = Unsafe.class.getDeclaredField("theUnsafe");
		field.setAccessible(true);
		Unsafe unsafe = (Unsafe) field.get(null);
		Watched entry = (Watched) unsafe.allocateInstance(Watched.class);
		CountingMap map = (CountingMap) unsafe.allocateInstance(CountingMap.class);
		entry.sent = new ArrayList<>();
		entry.map = map;
		ReflectionHelper.setPrivateValue(PlayerChunkMapEntry.class, entry, map, "playerChunkMap");
		ReflectionHelper.setPrivateValue(PlayerChunkMapEntry.class, entry, chunk, "chunk");
		ReflectionHelper.setPrivateValue(PlayerChunkMapEntry.class, entry, true, "sentToPlayers");
		return entry;
	}

	static final class Watched extends PlayerChunkMapEntry {
		private List<Packet<?>> sent;
		private CountingMap map;

		private Watched() {
			super(null, 0, 0);
		}

		@Override
		public void sendPacket(Packet<?> packet) {
			sent.add(packet);
		}

		List<Packet<?>> sent() {
			return sent;
		}

		int listed() {
			return map.listed;
		}
	}

	private static final class CountingMap extends PlayerChunkMap {
		private int listed;

		private CountingMap() {
			super(null);
		}

		@Override
		public void entryChanged(PlayerChunkMapEntry entry) {
			listed++;
		}
	}
}
