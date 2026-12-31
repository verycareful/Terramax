// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;

import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import net.minecraft.world.level.levelgen.structure.templatesystem.RuleTest;

/**
 * Vanilla's ore veins with Terramax's rocks added, so that every biome that has an ore, vanilla's
 * included, puts it into the right rocks.
 *
 * <p>All rocks are in vanilla's tag for ground that takes ores, so vanilla's own rules have to pass
 * them over. Otherwise they put ore in plain stone into a rock that never holds it, and wherever a
 * vein leaves out a block beside open air, as the game then goes on to the next rule.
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
					TerramaxBlocks.ROCKS.stream().flatMap(rock -> inRock(ore, rock).stream()),
					vanilla.targetStates().stream().map(OreFeatureProvider::outsideRocks)).toList();
			entries.add(key, new OreFeature(targets, vanilla.size(), vanilla.discardChanceOnAirExposure()));
		}));
	}

	private static Optional<BlockReplacement> inRock(final Ore ore, final Block rock) {
		return OreBlocks.of(ore, rock).map(block ->
				BlockReplacement.replace(new BlockMatchTest(rock), block.defaultBlockState()));
	}

	private static BlockReplacement outsideRocks(final BlockReplacement vanilla) {
		List<RuleTest> rocks = TerramaxBlocks.ROCKS.stream().<RuleTest>map(BlockMatchTest::new).toList();

		return BlockReplacement.replace(
				RuleTest.allOf(vanilla.target(), RuleTest.not(RuleTest.anyOf(rocks))), vanilla.state());
	}

	@Override
	public String getName() {
		return "Terramax Ore Veins";
	}
}
