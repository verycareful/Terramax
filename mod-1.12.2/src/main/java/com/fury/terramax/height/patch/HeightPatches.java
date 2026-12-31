// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import static com.fury.terramax.height.patch.Argument.NOTHING;
import static com.fury.terramax.height.patch.Argument.OBJECT_JUST_READ;
import static com.fury.terramax.height.patch.Argument.THIS;
import static com.fury.terramax.height.patch.Argument.all;
import static com.fury.terramax.height.patch.Argument.inheritedField;
import static com.fury.terramax.height.patch.Argument.local;
import static com.fury.terramax.height.patch.Argument.localNumber;
import static com.fury.terramax.height.patch.Argument.ownField;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.fury.terramax.height.patch.MethodPatch.Call;

import org.objectweb.asm.Opcodes;

/** Every place in the game that has a height limit of its own, and what it asks instead. */
final class HeightPatches {
	private static final String WORLD_TYPE = "Lnet/minecraft/world/World;";
	private static final String POS = "Lnet/minecraft/util/math/BlockPos;";
	private static final String STATE = "Lnet/minecraft/block/state/IBlockState;";
	private static final String LIGHT = "Lnet/minecraft/world/EnumSkyBlock;";
	private static final String SERVER = "Lnet/minecraft/server/MinecraftServer;";
	private static final String SENDER = "Lnet/minecraft/command/ICommandSender;";
	private static final String PLAYER = "Lnet/minecraft/entity/player/EntityPlayerMP;";

	private static final String CHUNK = "Lnet/minecraft/world/chunk/Chunk;";
	private static final String BUFFER = "Lnet/minecraft/network/PacketBuffer;";
	private static final String ENTITY = "Lnet/minecraft/entity/Entity;";
	private static final String RENDER_CHUNK = "Lnet/minecraft/client/renderer/chunk/RenderChunk;";

	private static final int HEIGHT = 256;
	private static final int TOP = 255;
	private static final int SECTIONS = 16;
	private static final int INSIDE_TOP = 248;
	private static final int LIGHT_CHECKS = 4096;
	private static final double EXACT_HEIGHT = 256.0D;
	private static final double EXACT_TOP = 255.0D;

	private static final Name UPDATE_TICK = Name.of("func_180650_b", "updateTick");
	private static final String UPDATE_TICK_TYPE = "(" + WORLD_TYPE + POS + STATE + "Ljava/util/Random;)V";
	private static final Name CAN_BLOCK_STAY = Name.of("func_180671_f", "canBlockStay");
	private static final Name EXECUTE = Name.of("func_184881_a", "execute");
	private static final String EXECUTE_TYPE = "(" + SERVER + SENDER + "[Ljava/lang/String;)V";
	private static final int EXECUTE_SENDER = 2;

	private final Map<String, List<ClassPatch>> byClass = new HashMap<>();

	private HeightPatches() {
	}

	/** By the class's full name, with dots. */
	static Map<String, List<ClassPatch>> byClass() {
		HeightPatches patches = new HeightPatches();
		patches.world();
		patches.chunks();
		patches.blocks();
		patches.playersAndEntities();
		patches.commands();
		patches.packets();
		patches.view();
		return patches.byClass;
	}

	private void world() {
		add("net.minecraft.world.World", new WorldHeightField());
		method("net.minecraft.world.World", Name.of("func_189509_E", "isOutsideBuildHeight"), "(" + POS + ")Z")
				.number(HEIGHT, Hook.HEIGHT, THIS);
		method("net.minecraft.world.World", Name.of("func_175663_a", "isAreaLoaded"), "(IIIIIIZ)Z")
				.number(HEIGHT, Hook.HEIGHT, THIS);
		method("net.minecraft.world.World", Name.of("func_175699_k", "getLight"), "(" + POS + ")I")
				.number(HEIGHT, Hook.HEIGHT, THIS)
				.number(TOP, Hook.TOP, THIS);
		method("net.minecraft.world.World", Name.of("func_175721_c", "getLight"), "(" + POS + "Z)I")
				.number(HEIGHT, Hook.HEIGHT, THIS)
				.number(TOP, Hook.TOP, THIS);
		method("net.minecraft.world.World", Name.of("canBlockFreezeBody"), "(" + POS + "Z)Z")
				.number(HEIGHT, Hook.HEIGHT, THIS);
		method("net.minecraft.world.World", Name.of("canSnowAtBody"), "(" + POS + "Z)Z")
				.number(HEIGHT, Hook.HEIGHT, THIS);

		Argument world = ownField(Name.of("field_76579_a", "world"));
		method("net.minecraft.world.WorldProvider", Name.of("getHeight"), "()I")
				.number(HEIGHT, Hook.HEIGHT, world);
		method("net.minecraft.world.WorldProvider", Name.of("getActualHeight"), "()I")
				.number(HEIGHT, Hook.HEIGHT, world);

		// Block updates that wait above this height would be left out when a chunk is saved.
		method("net.minecraft.world.WorldServer", Name.of("func_72920_a", "getPendingBlockUpdates"),
				"(Lnet/minecraft/world/chunk/Chunk;Z)Ljava/util/List;")
				.number(HEIGHT, Hook.HEIGHT, THIS);
	}

	private void chunks() {
		Argument cached = ownField(Name.of("field_72815_e", "world"));
		method("net.minecraft.world.ChunkCache", Name.of("func_180495_p", "getBlockState"), "(" + POS + ")" + STATE)
				.number(HEIGHT, Hook.HEIGHT, cached);
		method("net.minecraft.world.ChunkCache", Name.of("func_175629_a", "getLightForExt"),
				"(" + LIGHT + POS + ")I").clientOnly()
				.number(HEIGHT, Hook.HEIGHT, cached);
		method("net.minecraft.world.ChunkCache", Name.of("func_175628_b", "getLightFor"),
				"(" + LIGHT + POS + ")I").clientOnly()
				.number(HEIGHT, Hook.HEIGHT, cached);
		method("net.minecraft.world.ChunkCache", Name.of("isSideSolid"),
				"(" + POS + "Lnet/minecraft/util/EnumFacing;Z)Z")
				.number(HEIGHT, Hook.HEIGHT, cached);

		// One section list for blocks and one for entities.
		method("net.minecraft.world.chunk.Chunk", Name.of("<init>"), "(" + WORLD_TYPE + "II)V")
				.number(SECTIONS, 2, Hook.SECTIONS, local(1), 0, 1)
				.number(LIGHT_CHECKS, Hook.LIGHT_CHECKS, local(1));
		Argument world = ownField(Name.of("field_76637_e", "world"));
		method("net.minecraft.world.chunk.Chunk", Name.of("func_76615_h", "relightBlock"), "(III)V")
				.number(TOP, Hook.STORED_HEIGHT_MASK, world);
		// The running number counts sections first, then x, then z: the first two sixteens split off the
		// section, the third is the width of a chunk.
		method("net.minecraft.world.chunk.Chunk", Name.of("func_76594_o", "enqueueRelightChecks"), "()V")
				.number(LIGHT_CHECKS, 2, Hook.LIGHT_CHECKS, world, 0, 1)
				.number(SECTIONS, 4, Hook.SECTIONS, world, 0, 1)
				.number(HEIGHT, Hook.HEIGHT, world);
		method("net.minecraft.world.chunk.Chunk", Name.of("func_76606_c", "isEmptyBetween"), "(II)Z")
				.number(HEIGHT, Hook.HEIGHT, world)
				.number(TOP, Hook.TOP, world);

		method("net.minecraft.world.chunk.Chunk", Name.of("func_177431_a", "setLightFor"), "(" + LIGHT + POS + "I)V")
				.call(new Call("net/minecraft/world/chunk/Chunk", Name.of("func_76603_b", "generateSkylightMap"), "()V"),
						1, Hook.NEW_SECTION, local(2));

		// The first sixteen fills a variable that nothing reads.
		method("net.minecraft.world.chunk.storage.AnvilChunkLoader", Name.of("func_75823_a", "readChunkFromNBT"),
				"(" + WORLD_TYPE + "Lnet/minecraft/nbt/NBTTagCompound;)Lnet/minecraft/world/chunk/Chunk;")
				.number(SECTIONS, 2, Hook.SECTIONS, local(1), 1);
	}

	private void blocks() {
		method("net.minecraft.block.BlockGrass", UPDATE_TICK, UPDATE_TICK_TYPE)
				.number(HEIGHT, Hook.HEIGHT, local(1));
		method("net.minecraft.block.BlockChorusFlower", UPDATE_TICK, UPDATE_TICK_TYPE)
				.number(HEIGHT, Hook.HEIGHT, local(1));
		method("net.minecraft.block.BlockVine", UPDATE_TICK, UPDATE_TICK_TYPE)
				.number(TOP, Hook.TOP, local(1));
		method("net.minecraft.block.BlockStaticLiquid", UPDATE_TICK, UPDATE_TICK_TYPE)
				.number(HEIGHT, Hook.HEIGHT, local(1));
		method("net.minecraft.block.BlockStaticLiquid", Name.of("func_176368_m", "getCanBlockBurn"),
				"(" + WORLD_TYPE + POS + ")Z")
				.number(HEIGHT, Hook.HEIGHT, local(1));
		method("net.minecraft.block.BlockMushroom", CAN_BLOCK_STAY, "(" + WORLD_TYPE + POS + STATE + ")Z")
				.number(HEIGHT, Hook.HEIGHT, local(1));
		method("net.minecraft.block.BlockLilyPad", CAN_BLOCK_STAY, "(" + WORLD_TYPE + POS + STATE + ")Z")
				.number(HEIGHT, Hook.HEIGHT, local(1));
		method("net.minecraft.tileentity.TileEntityBeacon", Name.of("func_146003_y", "updateSegmentColors"), "()V")
				.number(HEIGHT, Hook.HEIGHT, inheritedField(Name.of("field_145850_b", "world"), WORLD_TYPE));
	}

	private void playersAndEntities() {
		method("net.minecraft.entity.Entity", Name.of("func_70065_x", "preparePlayerToSpawn"), "()V").clientOnly()
				.number(EXACT_HEIGHT, Hook.EXACT_HEIGHT_AROUND_ENTITY, THIS);
		method("net.minecraft.entity.player.EntityPlayerMP", Name.of("<init>"),
				"(" + SERVER + "Lnet/minecraft/world/WorldServer;Lcom/mojang/authlib/GameProfile;"
						+ "Lnet/minecraft/server/management/PlayerInteractionManager;)V")
				.number(EXACT_TOP, Hook.EXACT_TOP, local(2));
		method("net.minecraft.server.management.PlayerList", Name.of("func_72368_a", "recreatePlayerEntity"),
				"(" + PLAYER + "IZ)" + PLAYER)
				.number(EXACT_HEIGHT, Hook.EXACT_HEIGHT_AROUND_ENTITY, OBJECT_JUST_READ);
		method("net.minecraft.entity.item.EntityFallingBlock", Name.of("func_70071_h_", "onUpdate"), "()V")
				.number(HEIGHT, Hook.HEIGHT, inheritedField(Name.of("field_70170_p", "world"), WORLD_TYPE));

		String connection = "net.minecraft.network.NetHandlerPlayServer";
		Call buildLimit = new Call("net/minecraft/server/MinecraftServer",
				Name.of("func_71207_Z", "getBuildLimit"), "()I");
		method(connection, Name.of("func_147345_a", "processPlayerDigging"),
				"(Lnet/minecraft/network/play/client/CPacketPlayerDigging;)V")
				.call(buildLimit, 1, Hook.BUILD_LIMIT, THIS);
		method(connection, Name.of("func_184337_a", "processTryUseItemOnBlock"),
				"(Lnet/minecraft/network/play/client/CPacketPlayerTryUseItemOnBlock;)V")
				.call(buildLimit, 3, Hook.BUILD_LIMIT, THIS);
	}

	private void commands() {
		method("net.minecraft.command.CommandBase", Name.of("func_175757_a", "parseBlockPos"),
				"(" + SENDER + "[Ljava/lang/String;IZ)" + POS)
				.number(HEIGHT, Hook.HEIGHT_AROUND_SENDER, local(0));
		method("net.minecraft.command.CommandClone", EXECUTE, EXECUTE_TYPE)
				.number(HEIGHT, 2, Hook.HEIGHT_AROUND_SENDER, local(EXECUTE_SENDER), 0, 1);
		method("net.minecraft.command.CommandCompare", EXECUTE, EXECUTE_TYPE)
				.number(HEIGHT, 2, Hook.HEIGHT_AROUND_SENDER, local(EXECUTE_SENDER), 0, 1);
		method("net.minecraft.command.CommandFill", EXECUTE, EXECUTE_TYPE)
				.number(HEIGHT, Hook.HEIGHT_AROUND_SENDER, local(EXECUTE_SENDER));
		String position = "net.minecraft.command.CommandSpreadPlayers$Position";
		method(position, Name.of("func_111092_a", "getSpawnY"), "(" + WORLD_TYPE + ")I")
				.number(EXACT_HEIGHT, Hook.EXACT_HEIGHT, local(1));
		method(position, Name.of("func_111098_b", "isSafe"), "(" + WORLD_TYPE + ")Z")
				.number(EXACT_HEIGHT, Hook.EXACT_HEIGHT, local(1));
	}

	private void packets() {
		String packet = "net/minecraft/network/play/server/SPacketChunkData";
		Call size = new Call(packet, Name.of("func_189556_a", "calculateChunkSize"), "(" + CHUNK + "ZI)I");
		Call write = new Call(packet, Name.of("func_189555_a", "extractChunkData"), "(" + BUFFER + CHUNK + "ZI)I");
		method("net.minecraft.network.play.server.SPacketChunkData", Name.of("<init>"), "(" + CHUNK + "I)V")
				.lastArgument(size, Hook.CHUNK_FILTER, local(1))
				.result(size, 1, Hook.CHUNK_SIZE, local(1), 0)
				.call(write, 1, Hook.WRITE_CHUNK, NOTHING);
		// The first and last shift ask whether the packet has a section, the second finds its height.
		method("net.minecraft.world.chunk.Chunk", Name.of("func_186033_a", "read"), "(" + BUFFER + "IZ)V").clientOnly()
				.firstInto(Opcodes.ASTORE, 1, Hook.OPEN_CHUNK, all(local(1), THIS))
				.firstInto(Opcodes.ISTORE, 2, Hook.AVAILABLE, all(localNumber(2), local(1)))
				.leftShift(3, Hook.SECTION_BIT, local(1), 0, 2);

		String entry = "net.minecraft.server.management.PlayerChunkMapEntry";
		add(entry, new AddedField("com/fury/terramax/height/ChangeList", "terramax$changes",
				"Lit/unimi/dsi/fastutil/ints/IntSet;"));
		Argument map = ownField(Name.of("field_187282_b", "playerChunkMap"));
		method(entry, Name.of("func_187265_a", "blockChanged"), "(III)V")
				.leaveIf(Hook.NOTE_CHANGE, all(THIS, map, localNumber(1), localNumber(2), localNumber(3)));
		method(entry, Name.of("func_187280_d", "update"), "()V")
				.leaveIf(Hook.SEND_CHANGES, THIS);

		Argument world = ownField(Name.of("field_147300_g", "world"));
		method("net.minecraft.client.network.NetHandlerPlayClient", Name.of("func_147263_a", "handleChunkData"),
				"(Lnet/minecraft/network/play/server/SPacketChunkData;)V").clientOnly()
				.number(HEIGHT, 2, Hook.HEIGHT, world, 0, 1);
		method("net.minecraft.client.multiplayer.WorldClient", Name.of("func_73025_a", "doPreChunk"),
				"(IIZ)V").clientOnly()
				.number(HEIGHT, Hook.HEIGHT, THIS);
		method("net.minecraft.client.multiplayer.WorldClient", Name.of("func_147467_a", "playMoodSoundAndCheckLight"),
				"(II" + CHUNK + ")V").clientOnly()
				.number(TOP, Hook.RANDOM_HEIGHT_MASK, THIS);
	}

	private void view() {
		String frustum = "net.minecraft.client.renderer.ViewFrustum";
		Argument drawnWorld = ownField(Name.of("field_178167_b", "world"));
		Argument drawnSections = ownField(Name.of("field_178168_c", "countChunksY"));
		add(frustum, new AddedField("com/fury/terramax/height/ViewWindow", "terramax$lowest", "I"));
		method(frustum, Name.of("func_178159_a", "setCountChunksXYZ"), "(I)V").clientOnly()
				.number(SECTIONS, Hook.DRAWN_SECTIONS, all(drawnWorld, localNumber(1)));
		method(frustum, Name.of("func_178163_a", "updateChunkPositions"), "(DD)V").clientOnly()
				.first(Hook.FOLLOW, all(THIS, drawnWorld, drawnSections))
				.call(new Call("net/minecraft/client/renderer/chunk/RenderChunk", Name.of("func_189562_a", "setPosition"),
						"(III)V"), 1, Hook.PLACE, all(THIS, drawnSections));
		// The three divisions are for x, y and z.
		method(frustum, Name.of("func_178161_a", "getRenderChunk"), "(" + POS + ")" + RENDER_CHUNK).clientOnly()
				.result(new Call("net/minecraft/util/math/MathHelper", Name.of("func_76137_a", "intFloorDiv"), "(II)I"),
						3, Hook.PLACE_OF, all(THIS, drawnSections), 1);

		String renderer = "net.minecraft.client.renderer.RenderGlobal";
		String camera = "Lnet/minecraft/client/renderer/culling/ICamera;";
		Argument world = ownField(Name.of("field_72769_h", "world"));
		method(renderer, Name.of("func_174970_a", "setupTerrain"), "(" + ENTITY + "D" + camera + "IZ)V").clientOnly()
				.number(INSIDE_TOP, Hook.INSIDE_TOP, world);
		method(renderer, Name.of("func_181562_a", "getRenderChunkOffset"),
				"(" + POS + RENDER_CHUNK + "Lnet/minecraft/util/EnumFacing;)" + RENDER_CHUNK).clientOnly()
				.number(HEIGHT, Hook.HEIGHT, world);
		method(renderer, Name.of("func_180446_a", "renderEntities"), "(" + ENTITY + camera + "F)V").clientOnly()
				.number(EXACT_HEIGHT, Hook.EXACT_HEIGHT, world);

		method("net.minecraft.client.gui.GuiOverlayDebug", Name.of("call"), "()Ljava/util/List;").clientOnly()
				.number(HEIGHT, Hook.HEIGHT_HERE, NOTHING);
		method("net.minecraft.client.renderer.debug.DebugRendererChunkBorder", Name.of("func_190060_a", "render"),
				"(FJ)V").clientOnly()
				.number(EXACT_HEIGHT, Hook.EXACT_HEIGHT_HERE, NOTHING)
				.number(HEIGHT, 2, Hook.HEIGHT_HERE, NOTHING, 0, 1);
	}

	private MethodPatch method(String owner, Name name, String descriptor) {
		MethodPatch patch = new MethodPatch(name, descriptor);
		add(owner, patch);
		return patch;
	}

	private void add(String owner, ClassPatch patch) {
		byClass.computeIfAbsent(owner, key -> new ArrayList<>()).add(patch);
	}
}
