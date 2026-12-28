package com.fury.terramax.client.datagen;

import com.fury.terramax.block.TerramaxBlocks;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;

/** Says which tool mines each block, and lets ores form in the rocks. */
public class BlockTagsProvider extends FabricTagsProvider<Block> {
	public BlockTagsProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.BLOCK, registries);
	}

	@Override
	protected void addTags(final HolderLookup.Provider registries) {
		for (Block rock : TerramaxBlocks.ROCKS) {
			builder(BlockTags.MINEABLE_WITH_PICKAXE).add(rock.builtInRegistryHolder().key());
			builder(BlockTags.STONE_ORE_REPLACEABLES).add(rock.builtInRegistryHolder().key());
		}

		builder(BlockTags.MINEABLE_WITH_SHOVEL)
				.add(TerramaxBlocks.DESERT_GRAVEL.builtInRegistryHolder().key());
	}
}
