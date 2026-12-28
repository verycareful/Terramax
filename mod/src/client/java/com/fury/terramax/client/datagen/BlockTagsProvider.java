package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Says which tool mines each block, which are ores, and that ores form in the rocks. */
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

		for (OreBlocks.OreBlock ore : OreBlocks.ALL) {
			builder(BlockTags.MINEABLE_WITH_PICKAXE).add(ore.block().builtInRegistryHolder().key());
			builder(OreTags.of(ore.ore()).block()).add(ore.block().builtInRegistryHolder().key());
			toolFor(ore.ore()).ifPresent(tool -> builder(tool).add(ore.block().builtInRegistryHolder().key()));
		}
	}

	/** The weakest pickaxe that gets anything out of an ore, or empty where any does. */
	private static Optional<TagKey<Block>> toolFor(final Ore ore) {
		return switch (ore) {
			case COAL -> Optional.empty();
			case IRON, COPPER, LAPIS -> Optional.of(BlockTags.NEEDS_STONE_TOOL);
			case GOLD, REDSTONE, DIAMOND, EMERALD -> Optional.of(BlockTags.NEEDS_IRON_TOOL);
		};
	}
}
