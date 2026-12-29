// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.biome;

import com.fury.terramax.worldgen.TerramaxPlacements;

import java.util.List;

import net.minecraft.core.HolderGetter;
import net.minecraft.data.worldgen.BiomeDefaultFeatures;
import net.minecraft.data.worldgen.biome.OverworldBiomes;
import net.minecraft.data.worldgen.placement.CavePlacements;
import net.minecraft.data.worldgen.placement.OrePlacements;
import net.minecraft.data.worldgen.placement.VegetationPlacements;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Builds Terramax's biomes. Every biome goes through here so the grounded,
 * earthlike character stays consistent as the set grows.
 *
 * <p>Terrain flatness is deliberately absent from this class. Since 1.18 a biome
 * does not control its own terrain shape; the noise router does. A biome ends up
 * flat by being assigned climate parameters that only match flat terrain, which
 * is placement's job, not the biome definition's.
 */
public final class BiomeFactory {
	/** Cold, but above the freezing point where vanilla switches rain to snow. */
	private static final float STEPPE_TEMPERATURE = 0.25F;

	/** Arid. Drives dry grass and foliage tints. */
	private static final float STEPPE_DOWNFALL = 0.05F;

	/** Horses dominate. Open grassland is what they are for. */
	private static final int HORSE_WEIGHT = 12;

	/** Rabbits present but sparse. */
	private static final int RABBIT_WEIGHT = 4;

	/** Horses come in herds. */
	private static final IntProvider HORSE_GROUP = UniformInt.of(2, 6);

	/** Rabbits in pairs or threes. */
	private static final IntProvider RABBIT_GROUP = UniformInt.of(2, 3);

	/**
	 * Vanilla's ores, in its order, which every biome must share.
	 *
	 * <p>Its own list also puts magma on the bed of any water, however far from a volcano.
	 */
	private static final List<ResourceKey<PlacedFeature>> ORES = List.of(
			OrePlacements.ORE_COAL_UPPER, OrePlacements.ORE_COAL_LOWER, OrePlacements.ORE_IRON_UPPER,
			OrePlacements.ORE_IRON_MIDDLE, OrePlacements.ORE_IRON_SMALL, OrePlacements.ORE_GOLD,
			OrePlacements.ORE_GOLD_LOWER, OrePlacements.ORE_REDSTONE, OrePlacements.ORE_REDSTONE_LOWER,
			OrePlacements.ORE_DIAMOND, OrePlacements.ORE_DIAMOND_MEDIUM, OrePlacements.ORE_DIAMOND_LARGE,
			OrePlacements.ORE_DIAMOND_BURIED, OrePlacements.ORE_LAPIS, OrePlacements.ORE_LAPIS_BURIED,
			OrePlacements.ORE_COPPER);

	private BiomeFactory() {
	}

	/**
	 * Steppe: cold, dry, open grassland. Grass and effectively nothing else.
	 *
	 * <p>No trees, no flowers, and no extra vegetation by design. Precipitation is
	 * off, which is what makes it read as arid rather than merely cold.
	 */
	public static Biome steppe(
			final HolderGetter<PlacedFeature> placedFeatures,
			final HolderGetter<WorldCarver> carvers) {
		BiomeGenerationSettings.Builder generation = new BiomeGenerationSettings.Builder(placedFeatures, carvers);

		// Everything vanilla gives every overworld biome except its carvers, lava lakes, surface
		// freezing and blobs of other stone, dirt and gravel. Carvers and lakes cut the terrain's surface,
		// and below the sea a carved cave would be flooded to its ceiling. The blobs would lie
		// across the beds of rock. Surface freezing would cover water by the biome's one
		// temperature, where the terrain knows how cold each place is.
		generation.addFeature(GenerationStep.Decoration.LOCAL_MODIFICATIONS, TerramaxPlacements.AMETHYST_GEODE);
		BiomeDefaultFeatures.addDefaultMonsterRoom(generation);
		generation.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, CavePlacements.GLOW_LICHEN);
		BiomeDefaultFeatures.addDefaultSprings(generation);

		ORES.forEach(ore -> generation.addFeature(GenerationStep.Decoration.UNDERGROUND_ORES, ore));
		BiomeDefaultFeatures.addDefaultSoftDisks(generation);
		// Only schist and granite hold emeralds, so they stay with the mountains in any biome.
		BiomeDefaultFeatures.addExtraEmeralds(generation);

		// The meadow's grass without its flowers. Deliberately no trees and no
		// addDefaultExtraVegetation: the steppe is open ground.
		generation.addFeature(GenerationStep.Decoration.VEGETAL_DECORATION, VegetationPlacements.PATCH_GRASS_MEADOW);

		// Deliberately NOT BiomeDefaultFeatures.farmAnimals: that adds cows, sheep,
		// pigs and chickens. The steppe gets horses and rabbits and nothing else.
		MobSpawnSettings.Builder mobs = new MobSpawnSettings.Builder();
		mobs.addSpawn(EntityTypes.HORSE, HORSE_WEIGHT, HORSE_GROUP);
		mobs.addSpawn(EntityTypes.RABBIT, RABBIT_WEIGHT, RABBIT_GROUP);
		BiomeDefaultFeatures.commonSpawnWithZombieHorse(mobs);

		return OverworldBiomes.baseBiome(STEPPE_TEMPERATURE, STEPPE_DOWNFALL)
				.hasPrecipitation(false)
				.mobSpawnSettings(mobs.build())
				.generationSettings(generation.build())
				.build();
	}
}
