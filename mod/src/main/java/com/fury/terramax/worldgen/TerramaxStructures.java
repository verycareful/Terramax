// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.terrain.TerrainHeight;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BuiltinStructureSets;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Which structures generate in a Terramax world, and which of them fit anywhere in it. */
public final class TerramaxStructures {
	/**
	 * Structures that lie underground, in the sea or on a beach. The others would stand on the
	 * surface without a reason to be there, or need a biome that Terramax does not place.
	 */
	private static final List<ResourceKey<StructureSet>> FITTING = List.of(
			BuiltinStructureSets.STRONGHOLDS,
			BuiltinStructureSets.MINESHAFTS,
			BuiltinStructureSets.TRIAL_CHAMBERS,
			BuiltinStructureSets.TRAIL_RUINS,
			BuiltinStructureSets.SHIPWRECKS,
			BuiltinStructureSets.OCEAN_RUINS,
			BuiltinStructureSets.OCEAN_MONUMENTS,
			BuiltinStructureSets.BURIED_TREASURES);

	private TerramaxStructures() {
	}

	/** The structure sets that a Terramax world generates. */
	public static HolderLookup<StructureSet> fitting(final HolderLookup.RegistryLookup<StructureSet> all) {
		Set<StructureSet> fitting = FITTING.stream().map(all::get).flatMap(Optional::stream)
				.map(Holder::value).collect(Collectors.toUnmodifiableSet());

		return all.filterElements(fitting::contains);
	}

	/**
	 * Whether these are trial chambers that the ground does not cover. The game digs them at a fixed
	 * depth, which in deep sea lies above the floor.
	 */
	public static boolean sticksOut(
			final Holder<Structure> structure, final StructureStart start, final BiomeSource source,
			final RandomState randomState) {
		if (!structure.is(BuiltinStructures.TRIAL_CHAMBERS) || !(source instanceof TerramaxBiomeSource terramax)) {
			return false;
		}

		TerrainHeight terrain = terramax.columnsOf(randomState).world().terrain();

		return start.getPieces().stream().map(StructurePiece::getBoundingBox).anyMatch(box ->
				TerrainColumns.topBlockOf(terrain.lowestWithin(box.minX(), box.minZ(), box.maxX(), box.maxZ()))
						<= box.maxY());
	}

	/** Whether a structure may stand in every biome of a Terramax world. Never true in other worlds. */
	public static boolean fitsEveryBiome(final Structure structure, final BiomeSource source) {
		return fitsEveryBiome(structure.biomes()::contains, source);
	}

	/** The same for a structure of which only the test for its biomes is known. */
	public static boolean fitsEveryBiome(final Predicate<Holder<Biome>> validBiome, final BiomeSource source) {
		return source instanceof TerramaxBiomeSource && source.possibleBiomes().stream().allMatch(validBiome);
	}
}
