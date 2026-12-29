// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderSet;
import net.minecraft.data.worldgen.placement.CavePlacements;
import net.minecraft.data.worldgen.placement.MiscOverworldPlacements;
import net.minecraft.data.worldgen.placement.OrePlacements;
import net.minecraft.data.worldgen.placement.VegetationPlacements;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * What biomes made for vanilla's ground generate on Terramax's.
 *
 * <p>Left out are carvers and lava lakes, which cut the surface and flood below the sea; blobs of
 * other stone, dirt and gravel, which would lie across the beds of rock; stone with silverfish,
 * which would stand out in any other rock; magma under water far from a volcano; and freezing by
 * the biome's one temperature, where the terrain knows how cold each place is.
 */
final class BiomeFeatures {
	private static final Set<ResourceKey<PlacedFeature>> LEFT_OUT = Set.of(
			MiscOverworldPlacements.LAKE_LAVA_UNDERGROUND, MiscOverworldPlacements.LAKE_LAVA_SURFACE,
			MiscOverworldPlacements.FREEZE_TOP_LAYER,
			OrePlacements.ORE_DIRT, OrePlacements.ORE_GRAVEL,
			OrePlacements.ORE_GRANITE_UPPER, OrePlacements.ORE_GRANITE_LOWER,
			OrePlacements.ORE_DIORITE_UPPER, OrePlacements.ORE_DIORITE_LOWER,
			OrePlacements.ORE_ANDESITE_UPPER, OrePlacements.ORE_ANDESITE_LOWER,
			OrePlacements.ORE_TUFF, OrePlacements.ORE_INFESTED,
			CavePlacements.UNDERWATER_MAGMA);

	private static final int ORES = GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();

	private final Holder<PlacedFeature> geode;
	private final Holder<PlacedFeature> emerald;
	private final Holder<PlacedFeature> treesOnSnow;

	/** By the settings rather than the biome, so that settings changed by another mod count. */
	private final Map<BiomeGenerationSettings, BiomeGenerationSettings> adapted = new ConcurrentHashMap<>();

	BiomeFeatures(final HolderGetter<PlacedFeature> placedFeatures) {
		this.geode = placedFeatures.getOrThrow(TerramaxPlacements.AMETHYST_GEODE);
		this.emerald = placedFeatures.getOrThrow(OrePlacements.ORE_EMERALD);
		this.treesOnSnow = placedFeatures.getOrThrow(VegetationPlacements.TREES_GROVE);
	}

	BiomeGenerationSettings of(final BiomeGenerationSettings vanilla) {
		return adapted.computeIfAbsent(vanilla, this::adapt);
	}

	private BiomeGenerationSettings adapt(final BiomeGenerationSettings vanilla) {
		BiomeGenerationSettings.PlainBuilder builder = new BiomeGenerationSettings.PlainBuilder();
		List<HolderSet<PlacedFeature>> steps = vanilla.features();

		for (int step = 0; step < steps.size(); step++) {
			for (Holder<PlacedFeature> feature : steps.get(step)) {
				if (feature.is(CavePlacements.AMETHYST_GEODE)) {
					builder.addFeature(step, geode);
				} else if (LEFT_OUT.stream().noneMatch(feature::is)) {
					builder.addFeature(step, feature);
				}

				// A taiga's trees take on soil alone, and in the cold its soil lies under blocks of snow.
				if (feature.is(VegetationPlacements.TREES_TAIGA)) {
					builder.addFeature(step, treesOnSnow);
				}
			}

			// Only schist and granite hold emeralds, so they stay with the mountains in any biome.
			if (step == ORES && steps.get(step).stream().noneMatch(ore -> ore.is(OrePlacements.ORE_EMERALD))) {
				builder.addFeature(step, emerald);
			}
		}

		return builder.build();
	}
}
