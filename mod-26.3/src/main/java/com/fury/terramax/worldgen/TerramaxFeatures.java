// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;

import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;
import net.minecraft.world.level.levelgen.structure.templatesystem.BlockMatchTest;

/** What Terramax puts into its rocks beside vanilla's ores. */
public final class TerramaxFeatures {
	/** Shale that was pressed into slate, which is vanilla's deepslate. */
	public static final ResourceKey<Feature> SLATE = key("slate");
	public static final ResourceKey<Feature> ORE_QUARTZ = key("ore_quartz");

	/** As large as vanilla's blobs of granite. */
	private static final int SLATE_SIZE = 64;

	/** As large as vanilla's veins in the Nether. */
	private static final int QUARTZ_SIZE = 14;

	private TerramaxFeatures() {
	}

	public static void bootstrap(final BootstrapContext<Feature> context) {
		context.register(SLATE, new BuriedOreFeature(new OreFeature(
				new BlockMatchTest(TerramaxBlocks.SHALE), Blocks.DEEPSLATE.defaultBlockState(), SLATE_SIZE)));

		List<BlockReplacement> quartz = OreBlocks.ALL.stream().filter(ore -> ore.ore() == Ore.QUARTZ)
				.map(ore -> BlockReplacement.replace(
						new BlockMatchTest(ore.rock()), ore.block().defaultBlockState()))
				.toList();
		context.register(ORE_QUARTZ, new OreFeature(quartz, QUARTZ_SIZE));
	}

	private static ResourceKey<Feature> key(final String name) {
		return ResourceKey.create(Registries.FEATURE, Terramax.id(name));
	}
}
