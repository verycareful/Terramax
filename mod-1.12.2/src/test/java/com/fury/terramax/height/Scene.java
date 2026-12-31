// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import java.util.Random;

import net.minecraft.block.Block;
import net.minecraft.block.state.IBlockState;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.World;
import net.minecraft.world.WorldType;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/**
 * The same small piece of land at any height: flat ground, and a run of random building on it whose
 * blocks and light can be compared with those at another height.
 */
final class Scene {
	private static final int CHUNKS = 3;
	private static final int SECTION = 16;
	private static final int DEPTH = 24;
	private static final int ABOVE = 24;
	private static final int EDITS = 3000;
	/** Light from the edge of the loaded land reaches 15 blocks in. */
	private static final int EDGE = 16;
	private static final IBlockState[] BUILT_WITH = {Blocks.STONE.getDefaultState(), Blocks.GLASS.getDefaultState(),
			Blocks.GLOWSTONE.getDefaultState(), Blocks.LEAVES.getDefaultState(), Blocks.AIR.getDefaultState(),
			Blocks.AIR.getDefaultState(), Blocks.AIR.getDefaultState()};

	private final LooseWorld world;
	private final int ground;

	/** @param ground the first height above the ground */
	Scene(WorldType type, int ground) {
		this.world = new LooseWorld(type);
		this.ground = ground;
		for (int x = 0; x < CHUNKS; x++) {
			for (int z = 0; z < CHUNKS; z++) {
				world.put(flat(world, x, z, ground));
			}
		}
	}

	/** The land that is already in a world. */
	Scene(LooseWorld world, int ground) {
		this.world = world;
		this.ground = ground;
	}

	LooseWorld world() {
		return world;
	}

	private static Chunk flat(World world, int chunkX, int chunkZ, int ground) {
		Chunk chunk = new Chunk(world, chunkX, chunkZ);
		ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
		for (int y = 0; y < ground; y++) {
			if (sections[y / SECTION] == Chunk.NULL_BLOCK_STORAGE) {
				sections[y / SECTION] = new ExtendedBlockStorage(y / SECTION * SECTION, true);
			}
			for (int x = 0; x < SECTION; x++) {
				for (int z = 0; z < SECTION; z++) {
					sections[y / SECTION].set(x, y % SECTION, z, Blocks.STONE.getDefaultState());
				}
			}
		}
		chunk.generateSkylightMap();
		chunk.setTerrainPopulated(true);
		return chunk;
	}

	/** Builds and digs around the ground, and lets the light settle. */
	void build(long seed) {
		Random random = new Random(seed);
		int width = CHUNKS * SECTION;
		for (int i = 0; i < EDITS; i++) {
			BlockPos pos = new BlockPos(random.nextInt(width), ground - DEPTH + random.nextInt(DEPTH + ABOVE),
					random.nextInt(width));
			world.setBlockState(pos, BUILT_WITH[random.nextInt(BUILT_WITH.length)], 2);
		}
		settle();
	}

	void settle() {
		for (Chunk chunk : world.chunks()) {
			chunk.onTick(false);
		}
	}

	/** One number for every block and its light, from a little below the ground to a little above it. */
	long digest() {
		long digest = 1;
		int width = CHUNKS * SECTION;
		for (int y = ground - DEPTH - 1; y < ground + ABOVE + 1; y++) {
			for (int x = EDGE; x < width - EDGE; x++) {
				for (int z = EDGE; z < width - EDGE; z++) {
					BlockPos pos = new BlockPos(x, y, z);
					digest = 31 * digest + Block.getStateId(world.getBlockState(pos));
					digest = 31 * digest + world.getLightFor(EnumSkyBlock.SKY, pos);
					digest = 31 * digest + world.getLightFor(EnumSkyBlock.BLOCK, pos);
				}
			}
		}
		return digest;
	}
}
