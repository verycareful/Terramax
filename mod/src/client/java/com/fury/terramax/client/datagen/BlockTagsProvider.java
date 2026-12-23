package com.fury.terramax.client.datagen;

import com.fury.terramax.worldgen.RockBlocks;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;

/** Lets ores form in the blocks that rocks are shown as. */
public class BlockTagsProvider extends FabricTagsProvider<Block> {
	public BlockTagsProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.BLOCK, registries);
	}

	@Override
	protected void addTags(final HolderLookup.Provider registries) {
		for (Block block : RockBlocks.STAND_INS) {
			builder(BlockTags.STONE_ORE_REPLACEABLES).add(block.builtInRegistryHolder().key());
		}
	}
}
