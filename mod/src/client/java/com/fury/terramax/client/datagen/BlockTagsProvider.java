// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;
import com.fury.terramax.block.WorkedStone;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockItemTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.block.Block;

/** Says which tool mines each block, which are ores, and that the rocks are ground like vanilla's stone. */
public class BlockTagsProvider extends FabricTagsProvider<Block> {
	/**
	 * What vanilla lets happen on or in its stone: moss, sculk, dripstone, azalea roots, mossy boulders,
	 * bats, goats and broken goat horns.
	 *
	 * <p>The rocks are not in the tag for base stone, which most of these take in. Vanilla's blobs of
	 * andesite, diorite, gravel and the like replace whatever is in that one, and would lie across the
	 * beds of rock.
	 */
	private static final List<TagKey<Block>> LIKE_STONE = List.of(
			BlockTags.STONE_ORE_REPLACEABLES, BlockTags.MOSS_REPLACEABLE, BlockTags.SCULK_REPLACEABLE,
			BlockTags.DRIPSTONE_REPLACEABLE, BlockTags.AZALEA_ROOT_REPLACEABLE,
			BlockTags.FOREST_ROCK_CAN_PLACE_ON, BlockTags.BATS_SPAWNABLE_ON, BlockTags.GOATS_SPAWNABLE_ON,
			BlockTags.SNAPS_GOAT_HORN, ConventionalBlockTags.STONES);

	public BlockTagsProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.BLOCK, registries);
	}

	@Override
	protected void addTags(final HolderLookup.Provider registries) {
		addSolid();

		for (Block rock : TerramaxBlocks.ROCKS) {
			builder(BlockTags.MINEABLE_WITH_PICKAXE).add(rock.builtInRegistryHolder().key());
			LIKE_STONE.forEach(tag -> builder(tag).add(rock.builtInRegistryHolder().key()));
		}

		for (WorkedStone.Worked stone : WorkedStone.ALL) {
			stone.blocks().forEach(block ->
					builder(BlockTags.MINEABLE_WITH_PICKAXE).add(block.builtInRegistryHolder().key()));
			stone.cobbled().ifPresent(cobbled -> builder(ConventionalBlockTags.NORMAL_COBBLESTONES)
					.add(cobbled.block().builtInRegistryHolder().key()));

			stone.cuts().forEach(cut -> {
				builder(BlockItemTags.STAIRS.block()).add(cut.stairs().builtInRegistryHolder().key());
				builder(BlockItemTags.SLABS.block()).add(cut.slab().builtInRegistryHolder().key());
				cut.wall().ifPresent(wall ->
						builder(BlockItemTags.WALLS.block()).add(wall.builtInRegistryHolder().key()));
			});
		}

		builder(BlockTags.MINEABLE_WITH_SHOVEL)
				.add(TerramaxBlocks.DESERT_GRAVEL.builtInRegistryHolder().key());

		for (OreBlocks.OreBlock ore : OreBlocks.ALL) {
			builder(BlockTags.MINEABLE_WITH_PICKAXE).add(ore.block().builtInRegistryHolder().key());
			builder(OreTags.of(ore.ore()).block()).add(ore.block().builtInRegistryHolder().key());
			toolFor(ore.ore()).ifPresent(tool -> builder(tool).add(ore.block().builtInRegistryHolder().key()));
		}
	}

	/**
	 * Says that every block is solid. The game goes by this tag, not by the block's shape, for how high
	 * the ground reaches, and so for where ores, plants, rain and mobs go, and for what holds back water.
	 *
	 * <p>Stairs, slabs and walls are in it through vanilla's own tags for them.
	 */
	private void addSolid() {
		Stream.of(
				TerramaxBlocks.ROCKS.stream(), Stream.of(TerramaxBlocks.DESERT_GRAVEL),
				OreBlocks.ALL.stream().map(OreBlocks.OreBlock::block),
				WorkedStone.ALL.stream().flatMap(stone -> Stream.concat(
						stone.cuts().map(WorkedStone.Cut::block).filter(block -> block != stone.rock()),
						stone.chiseled().stream())))
				.flatMap(blocks -> blocks)
				.forEach(block -> builder(BlockTags.BLOCKS_MOTION_NO_LEAVES)
						.add(block.builtInRegistryHolder().key()));
	}

	/** The weakest pickaxe that gets anything out of an ore, or empty where any does. */
	private static Optional<TagKey<Block>> toolFor(final Ore ore) {
		return switch (ore) {
			case COAL, QUARTZ -> Optional.empty();
			case IRON, COPPER, LAPIS -> Optional.of(BlockTags.NEEDS_STONE_TOOL);
			case GOLD, REDSTONE, DIAMOND, EMERALD -> Optional.of(BlockTags.NEEDS_IRON_TOOL);
		};
	}
}
