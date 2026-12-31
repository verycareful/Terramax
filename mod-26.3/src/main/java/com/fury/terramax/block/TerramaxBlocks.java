// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.block;

import com.fury.terramax.Terramax;

import java.util.List;
import java.util.function.Function;

import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;

/** The blocks the ground is made of where vanilla has none that fit. */
public final class TerramaxBlocks {
	/** The dust under a block of desert gravel that is about to fall. */
	private static final ColorRGBA DESERT_GRAVEL_DUST = new ColorRGBA(0xFFCDBB8C);

	public static final Block LIMESTONE = rock("limestone", MapColor.WOOL, SoundType.CALCITE, 1.5F, 6.0F);
	public static final Block SANDSTONE = rock("sandstone", MapColor.SAND, SoundType.STONE, 1.2F, 4.0F);
	public static final Block MOUNTAIN_SANDSTONE =
			rock("mountain_sandstone", MapColor.STONE, SoundType.STONE, 1.2F, 4.0F);
	public static final Block RIFT_SANDSTONE =
			rock("rift_sandstone", MapColor.COLOR_ORANGE, SoundType.STONE, 1.2F, 4.0F);
	public static final Block SHALE = rock("shale", MapColor.COLOR_GRAY, SoundType.DEEPSLATE_TILES, 0.9F, 3.0F);
	public static final Block GNEISS = rock("gneiss", MapColor.STONE, SoundType.DEEPSLATE, 2.0F, 6.0F);
	public static final Block SCHIST =
			rock("schist", MapColor.COLOR_LIGHT_GRAY, SoundType.POLISHED_DEEPSLATE, 1.25F, 5.0F);
	public static final Block GRANITE = rock("granite", MapColor.METAL, SoundType.STONE, 2.5F, 8.0F);
	public static final Block FLOW_BASALT = rock("flow_basalt", MapColor.COLOR_BLACK, SoundType.BASALT, 1.8F, 6.0F);
	public static final Block ASH_STONE = rock("ash_stone", MapColor.TERRACOTTA_CYAN, SoundType.TUFF, 0.6F, 1.5F);

	public static final Block DESERT_GRAVEL = register("desert_gravel",
			properties -> new ColoredFallingBlock(DESERT_GRAVEL_DUST, properties),
			BlockBehaviour.Properties.of().mapColor(MapColor.SAND)
					.instrument(NoteBlockInstrument.SNARE).strength(0.6F).sound(SoundType.GRAVEL));

	/** Every rock. */
	public static final List<Block> ROCKS = List.of(
			LIMESTONE, SANDSTONE, MOUNTAIN_SANDSTONE, RIFT_SANDSTONE, SHALE, GNEISS, SCHIST, GRANITE,
			FLOW_BASALT, ASH_STONE);

	private TerramaxBlocks() {
	}

	/** Registers the blocks, which loading their classes does, and the creative tab that lists them. */
	public static void register() {
		OreBlocks.register();
		WorkedStone.register();
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, Terramax.id("blocks"),
				FabricCreativeModeTab.builder()
						.title(Component.translatable("itemGroup.terramax.blocks"))
						.icon(() -> new ItemStack(LIMESTONE))
						.displayItems((parameters, output) -> {
							ROCKS.forEach(output::accept);
							output.accept(DESERT_GRAVEL);
							OreBlocks.ALL.forEach(ore -> output.accept(ore.block()));
							WorkedStone.ALL.forEach(stone -> stone.blocks().forEach(output::accept));
						})
						.build());
	}

	/** @param hardness how long it takes to mine. Vanilla's stone has 1.5 and a resistance of 6 */
	private static Block rock(
			final String name, final MapColor colour, final SoundType sound,
			final float hardness, final float resistance) {
		return register(name, Block::new, BlockBehaviour.Properties.of()
				.mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM).sound(sound)
				.requiresCorrectToolForDrops().strength(hardness, resistance));
	}

	static Block register(
			final String name, final Function<BlockBehaviour.Properties, Block> factory,
			final BlockBehaviour.Properties properties) {
		Identifier id = Terramax.id(name);
		ResourceKey<Block> blockKey = ResourceKey.create(Registries.BLOCK, id);
		ResourceKey<Item> itemKey = ResourceKey.create(Registries.ITEM, id);
		Block block = Registry.register(
				BuiltInRegistries.BLOCK, blockKey, factory.apply(properties.setId(blockKey)));
		BlockItem item = new BlockItem(block, new Item.Properties().setId(itemKey).useBlockDescriptionPrefix());
		item.registerBlocks(Item.BY_BLOCK, item);
		Registry.register(BuiltInRegistries.ITEM, itemKey, item);

		return block;
	}
}
