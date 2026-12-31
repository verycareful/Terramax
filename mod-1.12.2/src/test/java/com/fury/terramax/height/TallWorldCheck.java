// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import java.io.File;
import java.util.UUID;
import java.util.concurrent.Callable;

import net.minecraft.block.Block;
import net.minecraft.block.BlockLilyPad;
import net.minecraft.block.state.IBlockState;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.item.EntityFallingBlock;
import net.minecraft.init.Blocks;
import net.minecraft.network.play.server.SPacketBlockChange;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.datafix.DataFixesManager;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ChunkCache;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.AnvilChunkLoader;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.SaveHandler;

import org.apache.commons.lang3.tuple.Pair;

/** What a world of the full height has to do: hold blocks, light them, save them, and refuse to shrink. */
public final class TallWorldCheck implements Callable<String> {
	static {
		// Before the first block is named.
		LooseWorld.startGame();
	}

	private static final IBlockState STONE = Blocks.STONE.getDefaultState();
	private static final IBlockState AIR = Blocks.AIR.getDefaultState();
	private static final IBlockState TORCH = Blocks.TORCH.getDefaultState();
	private static final int TOP = Heights.MAX - 1;
	private static final int LOW_GROUND = 100;
	private static final int SEED = 5;
	private static final int MIDDLE = 24;
	private static final int WHOLE_CHUNK = 0xFFFF;
	private static final int TICK_MILLIS = 50;
	private static final int NANOS_IN_MILLI = 1_000_000;

	private final File folder;
	private final WorldType tall;

	public TallWorldCheck(String folder) {
		this.folder = new File(folder, UUID.randomUUID().toString());
		this.tall = new Steps(Heights.MAX);
	}

	@Override
	public String call() throws Exception {
		blocksReachTheTop();
		lightIsTheSameAtEveryHeight();
		aHighShaftOpensAndCloses();
		wrongLightIsFoundAgain();
		aBlockHighOverTheGroundIsQuick();
		chunksComeBackAsSaved();
		aSmallerWorldIsRecognised();
		oddHeightsAreRefused();
		theGameUsesTheWholeHeight();
		chunksReachThePlayer();
		changesReachThePlayer();
		whatIsDrawnFollowsThePlayer();
		return "worlds " + Heights.MAX + " blocks tall hold, light and save their blocks";
	}

	private void blocksReachTheTop() {
		LooseWorld world = new Scene(tall, LOW_GROUND).world();
		same("height", Heights.MAX, world.getHeight());
		same("height of play", Heights.MAX, world.getActualHeight());
		for (int y : new int[] {0, Heights.VANILLA - 1, Heights.VANILLA, TOP}) {
			BlockPos pos = new BlockPos(MIDDLE, y, MIDDLE);
			world.setBlockState(pos, AIR);
			same("placed at " + y, true, world.setBlockState(pos, STONE));
			same("block at " + y, STONE, world.getBlockState(pos));
			same("cached block at " + y, STONE, new ChunkCache(world, pos, pos, 1).getBlockState(pos));
			same("broken at " + y, true, world.setBlockToAir(pos));
			same("air at " + y, AIR, world.getBlockState(pos));
		}
		same("placed above the top", false, world.setBlockState(new BlockPos(MIDDLE, Heights.MAX, MIDDLE), STONE));
		same("placed below the bottom", false, world.setBlockState(new BlockPos(MIDDLE, -1, MIDDLE), STONE));

		for (int y : new int[] {Heights.VANILLA - 1, Heights.VANILLA, TOP}) {
			BlockPos torch = new BlockPos(MIDDLE, y, MIDDLE);
			world.setBlockState(torch.down(), STONE);
			world.setBlockState(torch, TORCH);
			same("torch at " + y, 14, world.getLightFor(EnumSkyBlock.BLOCK, torch));
			same("beside the torch at " + y, 13, world.getLightFor(EnumSkyBlock.BLOCK, torch.east()));
			same("sky over the torch at " + y, 15, world.getLightFor(EnumSkyBlock.SKY, torch.up()));
			world.setBlockToAir(torch);
			same("torch gone at " + y, 0, world.getLightFor(EnumSkyBlock.BLOCK, torch.east()));
		}
	}

	/** The grounds stand at the same place within a section, and the last as far below its top as in 256. */
	private void lightIsTheSameAtEveryHeight() {
		long low = built(tall, 100).digest();
		same("light across 256", low, built(tall, 244).digest());
		same("light at 1,508", low, built(tall, 1508).digest());
		same("light at the top", built(WorldType.DEFAULT, 228).digest(), built(tall, 2020).digest());
	}

	private Scene built(WorldType type, int ground) {
		Scene scene = new Scene(type, ground);
		scene.build(SEED);
		return scene;
	}

	private void aHighShaftOpensAndCloses() {
		int ground = 1508;
		int depth = 100;
		LooseWorld world = new Scene(tall, ground).world();
		BlockPos lid = new BlockPos(MIDDLE, ground - 1, MIDDLE);
		BlockPos bottom = lid.down(depth);
		for (int down = 0; down <= depth; down++) {
			world.setBlockToAir(lid.down(down));
		}
		same("sky in an open shaft", 15, world.getLightFor(EnumSkyBlock.SKY, bottom));
		world.setBlockState(lid, STONE);
		same("sky in a closed shaft", 0, world.getLightFor(EnumSkyBlock.SKY, bottom));
		world.setBlockToAir(lid);
		same("sky in a shaft that is open again", 15, world.getLightFor(EnumSkyBlock.SKY, bottom));
	}

	/** The game goes round every column of every section, a few at each tick, and corrects their light. */
	private void wrongLightIsFoundAgain() {
		int ground = 1508;
		LooseWorld world = new Scene(tall, ground).world();
		BlockPos pos = new BlockPos(MIDDLE, ground + 1, MIDDLE);
		Chunk chunk = world.getChunk(pos);
		chunk.setLightFor(EnumSkyBlock.BLOCK, pos, 9);
		chunk.resetRelightChecks();
		int perTick = 8;
		for (int tick = 0; tick < Heights.lightChecks(world) / perTick; tick++) {
			chunk.enqueueRelightChecks();
		}
		same("light that was wrong", 0, world.getLightFor(EnumSkyBlock.BLOCK, pos));
	}

	/** Such a block shades a column of almost two thousand blocks, and light comes in from its sides. */
	private void aBlockHighOverTheGroundIsQuick() {
		// The first world only makes Java compile the code.
		long millis = 0;
		for (int round = 0; round < 2; round++) {
			LooseWorld world = new Scene(tall, LOW_GROUND).world();
			BlockPos pos = new BlockPos(MIDDLE, TOP, MIDDLE);
			world.setBlockState(pos, STONE);
			world.setBlockToAir(pos);
			long start = System.nanoTime();
			world.setBlockState(pos, STONE);
			millis = (System.nanoTime() - start) / NANOS_IN_MILLI;
			same("light under a high block", 14, world.getLightFor(EnumSkyBlock.SKY, pos.down(500)));
		}
		if (millis > TICK_MILLIS) {
			throw new AssertionError("a block at " + TOP + " took " + millis + " ms, longer than a tick");
		}
	}

	private void chunksComeBackAsSaved() throws Exception {
		Scene scene = built(tall, 1508);
		LooseWorld world = scene.world();
		BlockPos bottom = new BlockPos(0, 0, 0);
		BlockPos top = new BlockPos(0, TOP, 0);
		Chunk ends = new Chunk(world, -1, -1);
		set(ends, bottom);
		set(ends, top);
		ends.generateSkylightMap();

		AnvilChunkLoader saving = new AnvilChunkLoader(folder, DataFixesManager.createFixer());
		saving.saveChunk(world, ends);
		for (Chunk chunk : world.chunks()) {
			saving.saveChunk(world, chunk);
		}
		saving.flush();

		AnvilChunkLoader loading = new AnvilChunkLoader(folder, DataFixesManager.createFixer());
		LooseWorld again = new LooseWorld(tall);
		for (Chunk chunk : world.chunks()) {
			again.put(loading.loadChunk(again, chunk.x, chunk.z));
		}
		same("a chunk after saving", scene.digest(), new Scene(again, 1508).digest());

		Chunk endsAgain = loading.loadChunk(again, -1, -1);
		same("the lowest block after saving", STONE, endsAgain.getBlockState(bottom));
		same("the highest block after saving", STONE, endsAgain.getBlockState(top));
		int sections = 0;
		for (ExtendedBlockStorage section : endsAgain.getBlockStorageArray()) {
			sections += section == Chunk.NULL_BLOCK_STORAGE ? 0 : 1;
		}
		same("sections with something in them", 2, sections);
	}

	private static void set(Chunk chunk, BlockPos pos) {
		int index = pos.getY() / Heights.SECTION;
		ExtendedBlockStorage section = new ExtendedBlockStorage(index * Heights.SECTION, true);
		section.set(pos.getX(), pos.getY() % Heights.SECTION, pos.getZ(), STONE);
		chunk.getBlockStorageArray()[index] = section;
	}

	private void aSmallerWorldIsRecognised() {
		same("a usual world", Heights.VANILLA, opened("usual", Heights.VANILLA));
		same("a new tall world", 512, opened("tall", 512));
		same("a world that grows", Heights.MAX, opened("tall", Heights.MAX));
		same("a world that would shrink", Heights.MAX, opened("tall", 512));
		same("a world that would lose its world type", Heights.MAX, opened("tall", Heights.VANILLA));
	}

	private int opened(String world, int height) {
		MapStorage storage = new MapStorage(new SaveHandler(folder, world, false, null));
		int recorded = HeightRecord.check(storage, height);
		storage.saveAllData();
		return recorded;
	}

	private void oddHeightsAreRefused() {
		for (int height : new int[] {240, 300, 2064}) {
			try {
				new LooseWorld(new Steps(height));
			} catch (IllegalStateException e) {
				continue;
			}
			throw new AssertionError("a world " + height + " blocks tall was let through");
		}
	}

	private void theGameUsesTheWholeHeight() throws Exception {
		LooseWorld world = new Scene(tall, LOW_GROUND).world();

		BlockPos sand = new BlockPos(MIDDLE, TOP - 1, MIDDLE);
		world.setBlockState(sand, Blocks.SAND.getDefaultState(), 2);
		EntityFallingBlock falling = new EntityFallingBlock(world, sand.getX() + 0.5D, sand.getY(), sand.getZ() + 0.5D,
				Blocks.SAND.getDefaultState());
		// Above the world's height the game gives up on falling sand after a hundred ticks.
		for (int tick = 0; tick < 150; tick++) {
			falling.onUpdate();
		}
		same("sand still falling", false, falling.isDead);

		BlockPos lily = new BlockPos(MIDDLE, 1000, MIDDLE);
		world.setBlockState(lily.down(), Blocks.WATER.getDefaultState(), 2);
		same("a lily pad on high water", true,
				((BlockLilyPad) Blocks.WATERLILY).canBlockStay(world, lily, Blocks.WATERLILY.getDefaultState()));

		BlockPos high = new BlockPos(MIDDLE, 1000, MIDDLE + 5);
		world.setBlockState(high, STONE, 2);
		ChunkCache cache = new ChunkCache(world, high, high.up(), 1);
		same("a solid side", true, cache.isSideSolid(high, EnumFacing.UP, false));
		same("cached light in a block", 0, cache.getLightFor(EnumSkyBlock.SKY, high));
		same("light to draw a block with", 0, cache.getCombinedLight(high, 0));
		same("light on a block", 15, world.getLight(high.up()));
		same("light in a block", 0, world.getLight(high));
		same("light in a block, looked at closely", 0, world.getLight(high, false));
		same("snow on a mountain", true, world.canSnowAt(high.up(), true));
		same("frozen water on a mountain", true, world.canBlockFreezeNoWater(lily.down()));
		same("a chunk with something high up", false, world.getChunk(high).isEmptyBetween(990, 1010));

		String[] arguments = {"1", String.valueOf(TOP), "2"};
		same("a position in a command", new BlockPos(1, TOP, 2), CommandBase.parseBlockPos(sender(world), arguments, 0, false));
	}

	private void chunksReachThePlayer() throws Exception {
		LooseWorld server = built(tall, 1508).world();
		LooseWorld player = new LooseWorld(tall);
		for (Chunk chunk : server.chunks()) {
			Chunk received = new Chunk(player, chunk.x, chunk.z);
			player.put(received);
			Packets.receive(received, new SPacketChunkData(chunk, WHOLE_CHUNK));
		}
		same("land after sending", new Scene(server, 1508).digest(), new Scene(player, 1508).digest());

		// A part of a chunk leaves the rest as it was.
		BlockPos changed = new BlockPos(MIDDLE, 1510, MIDDLE);
		BlockPos untold = new BlockPos(MIDDLE, 900, MIDDLE);
		server.setBlockState(changed, Blocks.GOLD_BLOCK.getDefaultState(), 2);
		server.setBlockState(untold, Blocks.GOLD_BLOCK.getDefaultState(), 2);
		Packets.receive(player.getChunk(changed),
				new SPacketChunkData(server.getChunk(changed), 1 << changed.getY() / Heights.SECTION));
		same("a changed section", Blocks.GOLD_BLOCK.getDefaultState(), player.getBlockState(changed));
		same("a section nobody told of", STONE, player.getBlockState(untold));

		Chunk fullest = new Chunk(server, 9, 9);
		int state = 0;
		for (int index = 0; index < Heights.sections(server); index++) {
			ExtendedBlockStorage section = new ExtendedBlockStorage(index * Heights.SECTION, true);
			for (int i = 0; i < 4096; i++) {
				IBlockState next = Block.BLOCK_STATE_IDS.getByValue(state++ % Block.BLOCK_STATE_IDS.size());
				section.set(i & 15, i >> 8, i >> 4 & 15, next == null ? STONE : next);
			}
			fullest.getBlockStorageArray()[index] = section;
		}
		Chunk received = new Chunk(player, 9, 9);
		Packets.receive(received, new SPacketChunkData(fullest, WHOLE_CHUNK));
		for (int y = 0; y < Heights.MAX; y += 5) {
			same("the fullest chunk at " + y, fullest.getBlockState(3, y, 7), received.getBlockState(3, y, 7));
		}
	}

	private void changesReachThePlayer() throws Exception {
		LooseWorld world = new Scene(tall, LOW_GROUND).world();
		for (int count : new int[] {1, 2, 100}) {
			Packets.Watched entry = Packets.watch(world.getChunk(1, 1));
			for (int i = 0; i < count; i++) {
				entry.blockChanged(i % Heights.SECTION, 1000 + i / Heights.SECTION, 3);
				entry.blockChanged(i % Heights.SECTION, 1000 + i / Heights.SECTION, 3);
			}
			entry.update();
			entry.update();
			same("how often the chunk was listed as changed", 1, entry.listed());
			// Past 64 the game sends the sections instead of the blocks.
			same("packets for " + count + " blocks", count > 64 ? 1 : count, entry.sent().size());
			if (count == 1) {
				same("where the block is", new BlockPos(16, 1000, 19),
						((SPacketBlockChange) entry.sent().get(0)).getBlockPosition());
			}
		}
	}

	private void whatIsDrawnFollowsThePlayer() {
		int inWorld = Heights.MAX / Heights.SECTION;
		for (int distance : new int[] {2, 8, 12, 16, 32}) {
			int drawn = Math.min(inWorld, Math.max(16, 2 * distance + 1));
			for (int y = -50; y < Heights.MAX + 50; y += 7) {
				int lowest = TallView.lowest(y, inWorld, drawn);
				int player = Math.max(0, Math.min(inWorld - 1, y / Heights.SECTION));
				same("the player's section is drawn at " + y, true, TallView.placeOf(player, lowest, drawn) >= 0);
				for (int place = 0; place < drawn; place++) {
					int section = TallView.sectionAt(place, lowest, drawn);
					same("a section in the world", true, section >= 0 && section < inWorld);
					same("the place of a section", place, TallView.placeOf(section, lowest, drawn));
				}
				same("a section below", -1, TallView.placeOf(lowest - 1, lowest, drawn));
				same("a section above", -1, TallView.placeOf(lowest + drawn, lowest, drawn));
			}
		}
	}

	private static ICommandSender sender(World world) {
		return new ICommandSender() {
			@Override
			public String getName() {
				return "check";
			}

			@Override
			public boolean canUseCommand(int level, String command) {
				return true;
			}

			@Override
			public World getEntityWorld() {
				return world;
			}

			@Override
			public MinecraftServer getServer() {
				return null;
			}
		};
	}

	private static void same(String what, Object expected, Object found) {
		if (!expected.equals(found)) {
			throw new AssertionError(what + ": " + Pair.of(expected, found) + " (expected, found)");
		}
	}
}
