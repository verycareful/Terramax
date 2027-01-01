// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.biome.BiomeSpot;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.geology.SandstoneKind;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.world.DimensionBounds;
import com.fury.terramax.core.world.SpawnSearch;
import com.fury.terramax.core.world.StartChoice;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.core.world.WorldSettings;

import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.DoubleFunction;

import net.minecraft.core.BlockPos;
import net.minecraft.core.QuartPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;

import org.jspecify.annotations.Nullable;

/**
 * A world's terrain, remembering the columns each thread asked about last.
 *
 * <p>Generating a chunk asks for the same 256 columns through several density functions,
 * and a column costs far more than looking one up.
 */
public final class TerrainColumns {
	/** Slots along each axis. A chunk's width, so a chunk's columns never evict each other. */
	private static final int SLOTS_PER_AXIS = 16;

	private static final int SLOT_MASK = SLOTS_PER_AXIS - 1;

	/** The same for biomes, in biome cells. */
	private static final int BIOME_SLOTS_PER_AXIS = SLOTS_PER_AXIS / QuartPos.SIZE;

	private static final int BIOME_SLOT_MASK = BIOME_SLOTS_PER_AXIS - 1;

	/** From a block's lowest corner, which its coordinates name, to its middle. */
	static final float BLOCK_CENTRE = 0.5F;

	private final TerramaxWorld world;
	private final int generationVersion;
	private final Map<StartChoice, Optional<ChunkPos>> spawns = new ConcurrentHashMap<>();
	private final ThreadLocal<Slots> slots = ThreadLocal.withInitial(Slots::new);

	/** The start found last, null until one is. Written by the server's thread. */
	private volatile SpawnSearch.@Nullable Spawn start;

	public TerrainColumns(final long seed, final int generationVersion) {
		this.world = TerramaxWorld.create(seed, WorldSettings.forGenerationVersion(generationVersion));
		this.generationVersion = generationVersion;
	}

	/** The terrain of a level, or empty if it is not a Terramax world. */
	public static Optional<TerrainColumns> of(final ServerLevel level) {
		if (!(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)) {
			return Optional.empty();
		}

		OptionalInt version = TerrainFunction.generationVersionOf(
				generator.generatorSettings().value().noiseRouter().finalDensity());
		TerrainSource source = (TerrainSource) (Object) level.getChunkSource().randomState();

		return version.isPresent()
				? Optional.of(source.terramax$columns(version.getAsInt())) : Optional.empty();
	}

	public TerramaxWorld world() {
		return world;
	}

	public int generationVersion() {
		return generationVersion;
	}

	/**
	 * The chunk a new player starts in, or empty if the world has no suitable land.
	 *
	 * <p>The first call takes seconds: it solves the climate and rivers around the spawn,
	 * which generating the chunks there then reuses.
	 */
	public Optional<ChunkPos> spawn(final StartChoice choice) {
		return spawns.computeIfAbsent(choice, this::findSpawn);
	}

	/** Where the player starts, once it has been looked for. */
	public Optional<SpawnSearch.Spawn> start() {
		return Optional.ofNullable(start);
	}

	private Optional<ChunkPos> findSpawn(final StartChoice choice) {
		Optional<SpawnSearch.Spawn> found = SpawnSearch.find(world, choice);
		start = found.orElse(null);

		if (found.isEmpty()) {
			Terramax.LOGGER.warn("No land to start on for seed {}, starting at the origin", world.seed());
		}

		return found.map(place ->
				ChunkPos.containing(BlockPos.containing(place.worldX(), 0.0, place.worldZ())));
	}

	public TerrainColumn at(final int blockX, final int blockZ) {
		Slots recent = slots.get();
		int slot = slotOf(blockX, blockZ);
		TerrainColumn column = recent.columns[slot];

		if (column == null || recent.x[slot] != blockX || recent.z[slot] != blockZ) {
			column = world.terrain().columnAt(blockX, blockZ);
			recent.x[slot] = blockX;
			recent.z[slot] = blockZ;
			recent.columns[slot] = column;
			recent.covers[slot] = null;
		}

		return column;
	}

	private static int slotOf(final int blockX, final int blockZ) {
		return (blockX & SLOT_MASK) + (blockZ & SLOT_MASK) * SLOTS_PER_AXIS;
	}

	/** The rock at each height of a column, in blocks above the sea. Not remembered. */
	public DoubleFunction<Rock> rocksAt(final int blockX, final int blockZ) {
		return world.terrain().rocksAt(blockX, blockZ);
	}

	/** How sandstone looks in a column. Not remembered. */
	public SandstoneKind sandstoneAt(final int blockX, final int blockZ) {
		return world.terrain().sandstoneAt(blockX, blockZ, at(blockX, blockZ));
	}

	/** What lies on the rock of a column. */
	public GroundCover coverAt(final int blockX, final int blockZ) {
		TerrainColumn column = at(blockX, blockZ);
		Slots recent = slots.get();
		int slot = slotOf(blockX, blockZ);
		GroundCover cover = recent.covers[slot];

		if (cover == null) {
			cover = world.terrain().coverAt(blockX, blockZ, column);
			recent.covers[slot] = cover;
		}

		return cover;
	}

	/**
	 * The biome of a column.
	 *
	 * <p>Remembered for one column in each biome cell: the game asks again for every four blocks of
	 * height, hundreds of times over the height of the world, and a biome costs more than a column.
	 */
	public BiomeSpot biomeAt(final int blockX, final int blockZ) {
		Slots recent = slots.get();
		int slot = (QuartPos.fromBlock(blockX) & BIOME_SLOT_MASK)
				+ (QuartPos.fromBlock(blockZ) & BIOME_SLOT_MASK) * BIOME_SLOTS_PER_AXIS;
		BiomeSpot biome = recent.biomes[slot];

		if (biome == null || recent.biomeX[slot] != blockX || recent.biomeZ[slot] != blockZ) {
			biome = world.biomes().at(blockX, blockZ, at(blockX, blockZ), world.terrain());
			recent.biomeX[slot] = blockX;
			recent.biomeZ[slot] = blockZ;
			recent.biomes[slot] = biome;
		}

		return biome;
	}

	/** The highest block whose middle is under the surface, given in blocks above the sea. */
	public static int topBlockOf(final double surface) {
		return (int) Math.ceil(surface + DimensionBounds.SEA_LEVEL - BLOCK_CENTRE) - 1;
	}

	/**
	 * The highest block of water in a column whose ground lies lower. On dry ground, the sea's, or
	 * the ground itself where that is lower: in a basin the sea does not get into.
	 */
	public static int topWaterBlockOf(final TerrainColumn column) {
		return topBlockOf(
				column.isDry() ? Math.min(column.surface(), 0.0) : column.waterLevel());
	}

	/** Height of a block's middle above the sea, as terrain is measured. */
	public static double middleOf(final int blockY) {
		return blockY + BLOCK_CENTRE - DimensionBounds.SEA_LEVEL;
	}

	private static final class Slots {
		private final int[] x = new int[SLOTS_PER_AXIS * SLOTS_PER_AXIS];
		private final int[] z = new int[SLOTS_PER_AXIS * SLOTS_PER_AXIS];
		private final TerrainColumn[] columns = new TerrainColumn[SLOTS_PER_AXIS * SLOTS_PER_AXIS];

		/** Null until asked for. Belongs to the column in the same slot. */
		private final @Nullable GroundCover[] covers = new GroundCover[SLOTS_PER_AXIS * SLOTS_PER_AXIS];

		private final int[] biomeX = new int[BIOME_SLOTS_PER_AXIS * BIOME_SLOTS_PER_AXIS];
		private final int[] biomeZ = new int[BIOME_SLOTS_PER_AXIS * BIOME_SLOTS_PER_AXIS];
		private final @Nullable BiomeSpot[] biomes = new BiomeSpot[BIOME_SLOTS_PER_AXIS * BIOME_SLOTS_PER_AXIS];
	}
}
