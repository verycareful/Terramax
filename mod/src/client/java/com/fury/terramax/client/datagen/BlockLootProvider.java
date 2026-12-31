// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;
import com.fury.terramax.block.WorkedStone;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricBlockLootSubProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;

/** Blocks drop themselves, except for hard rocks, which break into cobble, and ores, which drop what vanilla's do. */
public class BlockLootProvider extends FabricBlockLootSubProvider {
	public BlockLootProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	public void generate() {
		WorkedStone.ALL.forEach(this::addStone);
		dropSelf(TerramaxBlocks.DESERT_GRAVEL);
		OreBlocks.ALL.forEach(ore -> add(ore.block(), drops(ore.ore(), ore.block())));
	}

	private void addStone(final WorkedStone.Worked stone) {
		stone.cobbled().ifPresentOrElse(
				cobbled -> add(stone.rock(), createSingleItemTableWithSilkTouch(stone.rock(), cobbled.block())),
				() -> dropSelf(stone.rock()));
		stone.chiseled().forEach(this::dropSelf);

		stone.cuts().forEach(cut -> {
			if (cut != stone.natural()) {
				dropSelf(cut.block());
			}

			dropSelf(cut.stairs());
			add(cut.slab(), this::createSlabItemTable);
			cut.wall().ifPresent(this::dropSelf);
		});
	}

	private LootTable.Builder drops(final Ore ore, final Block block) {
		return switch (ore) {
			case COAL -> createOreDrop(block, Items.COAL);
			case IRON -> createOreDrop(block, Items.RAW_IRON);
			case COPPER -> createCopperOreDrops(block);
			case GOLD -> createOreDrop(block, Items.RAW_GOLD);
			case REDSTONE -> createRedstoneOreDrops(block);
			case LAPIS -> createLapisOreDrops(block);
			case DIAMOND -> createOreDrop(block, Items.DIAMOND);
			case EMERALD -> createOreDrop(block, Items.EMERALD);
			case QUARTZ -> createOreDrop(block, Items.QUARTZ);
		};
	}
}
