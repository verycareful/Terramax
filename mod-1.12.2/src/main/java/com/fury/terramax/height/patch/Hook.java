// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;

/** A static method of ours that a patch calls. */
final class Hook {
	private static final String HEIGHTS = "com/fury/terramax/height/Heights";
	private static final String SKY_LIGHT = "com/fury/terramax/height/SkyLight";
	private static final String CHUNK_DATA = "com/fury/terramax/height/TallChunkData";
	private static final String CHANGES = "com/fury/terramax/height/TallChanges";
	private static final String VIEW = "com/fury/terramax/height/TallView";

	static final Hook HEIGHT = worldTo("of", "I");
	static final Hook TOP = worldTo("top", "I");
	static final Hook SECTIONS = worldTo("sections", "I");
	static final Hook LIGHT_CHECKS = worldTo("lightChecks", "I");
	static final Hook STORED_HEIGHT_MASK = worldTo("storedHeightMask", "I");
	static final Hook RANDOM_HEIGHT_MASK = worldTo("randomHeightMask", "I");
	static final Hook EXACT_HEIGHT = worldTo("exactly", "D");
	static final Hook EXACT_TOP = worldTo("exactlyTop", "D");
	static final Hook EXACT_HEIGHT_AROUND_ENTITY =
			new Hook(HEIGHTS, "exactlyAround", "(Lnet/minecraft/entity/Entity;)D");
	static final Hook HEIGHT_AROUND_SENDER =
			new Hook(HEIGHTS, "around", "(Lnet/minecraft/command/ICommandSender;)I");
	static final Hook BUILD_LIMIT = new Hook(HEIGHTS, "buildLimit",
			"(Lnet/minecraft/server/MinecraftServer;Lnet/minecraft/network/NetHandlerPlayServer;)I");
	static final Hook NEW_SECTION = new Hook(SKY_LIGHT, "onNewSection",
			"(Lnet/minecraft/world/chunk/Chunk;Lnet/minecraft/util/math/BlockPos;)V");
	static final Hook CHOOSE = new Hook(HEIGHTS, "choose",
			"(Lnet/minecraft/world/storage/WorldInfo;Lnet/minecraft/world/WorldProvider;)I");


	static final Hook CHUNK_FILTER = new Hook(CHUNK_DATA, "filter", "(ILnet/minecraft/world/chunk/Chunk;)I");
	static final Hook CHUNK_SIZE = new Hook(CHUNK_DATA, "sizeWithHeader", "(ILnet/minecraft/world/chunk/Chunk;)I");
	static final Hook WRITE_CHUNK = new Hook(CHUNK_DATA, "write",
			"(Lnet/minecraft/network/play/server/SPacketChunkData;Lnet/minecraft/network/PacketBuffer;"
					+ "Lnet/minecraft/world/chunk/Chunk;ZI)I");
	static final Hook OPEN_CHUNK = new Hook(CHUNK_DATA, "open",
			"(Lnet/minecraft/network/PacketBuffer;Lnet/minecraft/world/chunk/Chunk;)Lnet/minecraft/network/PacketBuffer;");
	static final Hook AVAILABLE = new Hook(CHUNK_DATA, "available", "(ILnet/minecraft/network/PacketBuffer;)I");
	static final Hook SECTION_BIT = new Hook(CHUNK_DATA, "bit", "(IILnet/minecraft/network/PacketBuffer;)I");

	static final Hook NOTE_CHANGE = new Hook(CHANGES, "note",
			"(Lnet/minecraft/server/management/PlayerChunkMapEntry;"
					+ "Lnet/minecraft/server/management/PlayerChunkMap;III)Z");
	static final Hook SEND_CHANGES = new Hook(CHANGES, "send",
			"(Lnet/minecraft/server/management/PlayerChunkMapEntry;)Z");

	static final Hook DRAWN_SECTIONS = new Hook(VIEW, "sections", "(Lnet/minecraft/world/World;I)I");
	static final Hook FOLLOW = new Hook(VIEW, "follow",
			"(Lnet/minecraft/client/renderer/ViewFrustum;Lnet/minecraft/world/World;I)V");
	static final Hook PLACE = new Hook(VIEW, "place", "(Lnet/minecraft/client/renderer/chunk/RenderChunk;III"
			+ "Lnet/minecraft/client/renderer/ViewFrustum;I)V");
	static final Hook PLACE_OF = new Hook(VIEW, "placeOf", "(ILnet/minecraft/client/renderer/ViewFrustum;I)I");
	static final Hook INSIDE_TOP = new Hook(VIEW, "insideTop", "(Lnet/minecraft/world/World;)I");
	static final Hook HEIGHT_HERE = new Hook(VIEW, "here", "()I");
	static final Hook EXACT_HEIGHT_HERE = new Hook(VIEW, "exactlyHere", "()D");

	private final String owner;
	private final String name;
	private final String descriptor;

	private Hook(String owner, String name, String descriptor) {
		this.owner = owner;
		this.name = name;
		this.descriptor = descriptor;
	}

	private static Hook worldTo(String name, String result) {
		return new Hook(HEIGHTS, name, "(Lnet/minecraft/world/World;)" + result);
	}

	MethodInsnNode call() {
		return new MethodInsnNode(Opcodes.INVOKESTATIC, owner, name, descriptor, false);
	}
}
