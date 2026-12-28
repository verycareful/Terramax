package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricBlockLootSubProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.LootTable;

/** Rocks and gravel drop themselves, and ores what vanilla's drop. */
public class BlockLootProvider extends FabricBlockLootSubProvider {
	public BlockLootProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	public void generate() {
		TerramaxBlocks.ROCKS.forEach(this::dropSelf);
		dropSelf(TerramaxBlocks.DESERT_GRAVEL);
		OreBlocks.ALL.forEach(ore -> add(ore.block(), drops(ore.ore(), ore.block())));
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
		};
	}
}
