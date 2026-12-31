// SPDX-License-Identifier: AGPL-3.0-only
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
 * <p>Left out are carvers and lava lakes, which cut the surface wherever it lies; blobs of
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

	private static final int LOCAL_CHANGES = GenerationStep.Decoration.LOCAL_MODIFICATIONS.ordinal();
	private static final int ORES = GenerationStep.Decoration.UNDERGROUND_ORES.ordinal();

	private final Holder<PlacedFeature> geode;
	private final Holder<PlacedFeature> emerald;
	private final Holder<PlacedFeature> quartz;
	private final Holder<PlacedFeature> slate;
	private final List<Holder<PlacedFeature>> highOres;
	private final Holder<PlacedFeature> treesOnSnow;

	/** By the settings rather than the biome, so that settings changed by another mod count. */
	private final Map<BiomeGenerationSettings, BiomeGenerationSettings> adapted = new ConcurrentHashMap<>();

	BiomeFeatures(final HolderGetter<PlacedFeature> placedFeatures) {
		this.geode = placedFeatures.getOrThrow(TerramaxPlacements.AMETHYST_GEODE);
		this.emerald = placedFeatures.getOrThrow(OrePlacements.ORE_EMERALD);
		this.quartz = placedFeatures.getOrThrow(TerramaxPlacements.ORE_QUARTZ);
		this.slate = placedFeatures.getOrThrow(TerramaxPlacements.SLATE);
		this.highOres = TerramaxPlacements.HIGH_ORES.stream()
				.<Holder<PlacedFeature>>map(ore -> placedFeatures.getOrThrow(ore.key())).toList();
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

			// These choose their own ground, and come last in every biome, as the game needs one order.
			if (step == LOCAL_CHANGES) {
				builder.addFeature(step, slate);
			} else if (step == ORES) {
				builder.addFeature(step, quartz);

				for (Holder<PlacedFeature> ore : highOres) {
					builder.addFeature(step, ore);
				}
			}
		}

		return builder.build();
	}
}
