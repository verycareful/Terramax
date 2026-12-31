// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;
import com.fury.terramax.block.WorkedStone;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * Says which items are ores, and lets the rocks and their cobble do the work of vanilla's stone. A world
 * without that stone has none to mine.
 */
public class ItemTagsProvider extends FabricTagsProvider<Item> {
	public ItemTagsProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.ITEM, registries);
	}

	@Override
	protected void addTags(final HolderLookup.Provider registries) {
		for (Block rock : TerramaxBlocks.ROCKS) {
			add(RockTags.ROCKS, rock);
			add(ConventionalItemTags.STONES, rock);
			addInsteadOfCobblestone(rock);
		}

		for (WorkedStone.Worked stone : WorkedStone.ALL) {
			add(RockTags.SMOOTH_ROCKS, stone.smooth().block());
			stone.cobbled().ifPresent(cobbled -> {
				add(ConventionalItemTags.NORMAL_COBBLESTONES, cobbled.block());
				addInsteadOfCobblestone(cobbled.block());
			});
			stone.cuts().forEach(cut -> {
				add(BlockItemTags.STAIRS.item(), cut.stairs());
				add(BlockItemTags.SLABS.item(), cut.slab());
				cut.wall().ifPresent(wall -> add(BlockItemTags.WALLS.item(), wall));
			});
		}

		for (OreBlocks.OreBlock ore : OreBlocks.ALL) {
			add(OreTags.of(ore.ore()).item(), ore.block());
		}
	}

	private void addInsteadOfCobblestone(final Block block) {
		add(RockTags.ROCKS_AND_COBBLE, block);
		add(ItemTags.STONE_TOOL_MATERIALS, block);
		add(ItemTags.STONE_CRAFTING_MATERIALS, block);
	}

	private void add(final TagKey<Item> tag, final Block block) {
		builder(tag).add(block.asItem().builtInRegistryHolder().key());
	}
}
