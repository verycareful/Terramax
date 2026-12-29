// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.OreFeatures;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;

/**
 * Vanilla's ore veins with Terramax's rocks added, so that every biome that has an ore, vanilla's
 * included, puts it into the right rocks.
 *
 * <p>A rock that never holds an ore is replaced by itself. All rocks are in vanilla's tag for ground
 * that takes ores, so vanilla's own rule would otherwise put a block of plain stone there.
 */
public class OreFeatureProvider extends FabricDynamicRegistryProvider {
	private static final Map<Ore, List<ResourceKey<Feature>>> VEINS = Map.of(
			Ore.COAL, List.of(OreFeatures.ORE_COAL, OreFeatures.ORE_COAL_BURIED),
			Ore.IRON, List.of(OreFeatures.ORE_IRON, OreFeatures.ORE_IRON_SMALL),
			Ore.COPPER, List.of(OreFeatures.ORE_COPPPER_SMALL, OreFeatures.ORE_COPPER_LARGE),
			Ore.GOLD, List.of(OreFeatures.ORE_GOLD, OreFeatures.ORE_GOLD_BURIED),
			Ore.REDSTONE, List.of(OreFeatures.ORE_REDSTONE),
			Ore.LAPIS, List.of(OreFeatures.ORE_LAPIS, OreFeatures.ORE_LAPIS_BURIED),
			Ore.DIAMOND, List.of(OreFeatures.ORE_DIAMOND_SMALL, OreFeatures.ORE_DIAMOND_MEDIUM,
					OreFeatures.ORE_DIAMOND_LARGE, OreFeatures.ORE_DIAMOND_BURIED),
			Ore.EMERALD, List.of(OreFeatures.ORE_EMERALD));

	public OreFeatureProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void configure(final HolderLookup.Provider registries, final Entries entries) {
		VEINS.forEach((ore, veins) -> veins.forEach(key -> {
			OreFeature vanilla = (OreFeature) registries.lookupOrThrow(Registries.FEATURE).getOrThrow(key).value();
			List<BlockReplacement> targets = Stream.concat(
					TerramaxBlocks.ROCKS.stream().map(rock -> inRock(ore, rock)),
					vanilla.targetStates().stream()).toList();
			entries.add(key, new OreFeature(targets, vanilla.size(), vanilla.discardChanceOnAirExposure()));
		}));
	}

	private static BlockReplacement inRock(final Ore ore, final Block rock) {
		return BlockReplacement.replace(
				new BlockMatchTest(rock), OreBlocks.of(ore, rock).orElse(rock).defaultBlockState());
	}

	@Override
	public String getName() {
		return "Terramax Ore Veins";
	}
}
