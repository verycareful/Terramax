// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.steps;

import java.util.Arrays;
import java.util.List;

import net.minecraft.block.state.IBlockState;
import net.minecraft.entity.EnumCreatureType;
import net.minecraft.init.Biomes;
import net.minecraft.init.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;
import net.minecraft.world.gen.IChunkGenerator;

/**
 * The land of the test world. Going east from the start there are three towers, one chunk wide, and
 * then a plateau with a sheer wall. Each tower has a dark room at its foot and a pool on its roof.
 */
final class StepsGenerator implements IChunkGenerator {
	private static final int SIZE = 16;
	private static final int PLAINS_TOP = 63;
	private static final int PLATEAU_TOP = 1500;
	private static final int PLATEAU_WEST = 14;
	private static final int PLATEAU_EAST = 25;
	private static final int SOIL = 3;
	private static final int ROOM_HEIGHT = 6;
	private static final int WALL = 3;
	private static final int DOOR = 7;
	private static final int DOOR_HEIGHT = 2;
	/** Every so many blocks a tower has a ring of light, to see how high one is. */
	private static final int RING = 100;

	private static final IBlockState AIR = Blocks.AIR.getDefaultState();
	private static final IBlockState STONE = Blocks.STONE.getDefaultState();

	private final World world;

	StepsGenerator(World world) {
		this.world = world;
	}

	@Override
	public Chunk generateChunk(int chunkX, int chunkZ) {
		Chunk chunk = new Chunk(world, chunkX, chunkZ);
		int roof = roofOf(chunkX, chunkZ);
		int ground = chunkX >= PLATEAU_WEST && chunkX <= PLATEAU_EAST ? PLATEAU_TOP : PLAINS_TOP;
		ExtendedBlockStorage[] sections = chunk.getBlockStorageArray();
		for (int y = 0; y <= Math.max(roof, ground); y++) {
			if (sections[y / SIZE] == Chunk.NULL_BLOCK_STORAGE) {
				sections[y / SIZE] = new ExtendedBlockStorage(y / SIZE * SIZE, world.provider.hasSkyLight());
			}
			for (int x = 0; x < SIZE; x++) {
				for (int z = 0; z < SIZE; z++) {
					IBlockState state = y <= ground ? landAt(y, ground) : towerAt(x, y, z, roof);
					if (state != AIR) {
						sections[y / SIZE].set(x, y % SIZE, z, state);
					}
				}
			}
		}
		Arrays.fill(chunk.getBiomeArray(), (byte) Biome.getIdForBiome(Biomes.PLAINS));
		chunk.generateSkylightMap();
		return chunk;
	}

	/** The highest block of the tower in a chunk, or 0 if it has none. */
	private static int roofOf(int chunkX, int chunkZ) {
		if (chunkZ != 0) {
			return 0;
		}
		switch (chunkX) {
			case 3:
				return 300;
			case 6:
				return 1000;
			case 9:
				return 2040;
			default:
				return 0;
		}
	}

	private static IBlockState landAt(int y, int top) {
		if (y == 0) {
			return Blocks.BEDROCK.getDefaultState();
		}
		if (y == top) {
			return Blocks.GRASS.getDefaultState();
		}
		return y > top - SOIL ? Blocks.DIRT.getDefaultState() : STONE;
	}

	private static IBlockState towerAt(int x, int y, int z, int roof) {
		boolean edge = x == 0 || z == 0 || x == SIZE - 1 || z == SIZE - 1;
		boolean inside = x >= WALL && z >= WALL && x < SIZE - WALL && z < SIZE - WALL;
		int storey = y - PLAINS_TOP;
		if (inside && storey <= ROOM_HEIGHT || z == DOOR && x < WALL && storey <= DOOR_HEIGHT) {
			return AIR;
		}
		if (y == roof && !edge) {
			return Blocks.WATER.getDefaultState();
		}
		return edge && y % RING == 0 ? Blocks.GLOWSTONE.getDefaultState() : STONE;
	}

	@Override
	public void populate(int chunkX, int chunkZ) {
	}

	@Override
	public boolean generateStructures(Chunk chunk, int chunkX, int chunkZ) {
		return false;
	}

	@Override
	public List<Biome.SpawnListEntry> getPossibleCreatures(EnumCreatureType type, BlockPos pos) {
		return world.getBiome(pos).getSpawnableList(type);
	}

	@Override
	public BlockPos getNearestStructurePos(World world, String name, BlockPos position, boolean findUnexplored) {
		return null;
	}

	@Override
	public void recreateStructures(Chunk chunk, int chunkX, int chunkZ) {
	}

	@Override
	public boolean isInsideStructure(World world, String name, BlockPos pos) {
		return false;
	}
}
