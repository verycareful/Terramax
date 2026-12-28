package com.fury.terramax.client.datagen;

import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;

/**
 * Says which items are ores, and lets every rock do cobblestone's work in stone tools and furnaces.
 * A world without vanilla's stone has no cobblestone to mine.
 */
public class ItemTagsProvider extends FabricTagsProvider<Item> {
	public ItemTagsProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.ITEM, registries);
	}

	@Override
	protected void addTags(final HolderLookup.Provider registries) {
		for (Block rock : TerramaxBlocks.ROCKS) {
			builder(ItemTags.STONE_TOOL_MATERIALS).add(rock.asItem().builtInRegistryHolder().key());
			builder(ItemTags.STONE_CRAFTING_MATERIALS).add(rock.asItem().builtInRegistryHolder().key());
		}

		for (OreBlocks.OreBlock ore : OreBlocks.ALL) {
			builder(OreTags.of(ore.ore()).item()).add(ore.block().asItem().builtInRegistryHolder().key());
		}
	}
}
