// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.MethodInsnNode;

/** A static method of ours that a patch calls. */
final class Hook {
	private static final String HEIGHTS = "com/fury/terramax/height/Heights";
	private static final String SKY_LIGHT = "com/fury/terramax/height/SkyLight";

	static final Hook HEIGHT = worldTo("of", "I");
	static final Hook TOP = worldTo("top", "I");
	static final Hook SECTIONS = worldTo("sections", "I");
	static final Hook LIGHT_CHECKS = worldTo("lightChecks", "I");
	static final Hook STORED_HEIGHT_MASK = worldTo("storedHeightMask", "I");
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
