// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.Terramax;
import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;
import com.fury.terramax.block.WorkedStone;

import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;

import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.MultiVariant;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.model.ModelLocationUtils;
import net.minecraft.client.data.models.model.ModelTemplate;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.data.models.model.TextureSlot;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Gives every block several looks, of which each place in the world gets one at random.
 *
 * <p>The looks of a block share their edges, so that patterns run on from one block to the next.
 * Turning a look would break that, so none is turned. A carved block has one look only.
 *
 * <p>An ore is its rock with a transparent picture on top. Vanilla's ores in stone and deepslate get
 * the same pictures, so that an ore looks alike in any rock.
 */
public class ModelProvider extends FabricModelProvider {
	private static final int LOOKS = 4;

	private static final TextureSlot ORE = TextureSlot.create("ore");
	private static final ModelTemplate ORE_IN_ROCK = new ModelTemplate(
			Optional.of(Terramax.id("block/ore")), Optional.empty(), TextureSlot.SIDE, TextureSlot.END, ORE);

	/** Rocks in layers, which show only from the side. */
	private static final List<Block> LAYERED = List.of(
			TerramaxBlocks.SANDSTONE, TerramaxBlocks.MOUNTAIN_SANDSTONE, TerramaxBlocks.RIFT_SANDSTONE,
			TerramaxBlocks.SHALE, TerramaxBlocks.GNEISS);

	public ModelProvider(final FabricPackOutput output) {
		super(output);
	}

	@Override
	public void generateBlockStateModels(final BlockModelGenerators generators) {
		TerramaxBlocks.ROCKS.forEach(rock -> addBlock(generators, rock));
		addBlock(generators, TerramaxBlocks.DESERT_GRAVEL);

		for (OreBlocks.OreBlock ore : OreBlocks.ALL) {
			addLooks(generators, ore.block(), look -> oreModel(
					generators, ore.block(), ore.ore(), side(ore.rock(), look), end(ore.rock(), look), look));
		}

		for (WorkedStone.Worked worked : WorkedStone.ALL) {
			worked.cuts().forEach(cut -> addCut(generators, cut, worked.rock()));
			worked.chiseled().forEach(generators::createTrivialCube);
		}

		Material stone = TextureMapping.getBlockTexture(Blocks.STONE);
		Material deepslate = TextureMapping.getBlockTexture(Blocks.DEEPSLATE);
		Material deepslateEnd = TextureMapping.getBlockTexture(Blocks.DEEPSLATE, "_top");

		for (Ore ore : Ore.values()) {
			ore.inStone().ifPresent(block -> addLooks(generators, block,
					look -> oreModel(generators, block, ore, stone, stone, look)));
			ore.inDeepslate().ifPresent(block -> addLooks(generators, block,
					look -> oreModel(generators, block, ore, deepslate, deepslateEnd, look)));
		}
	}

	@Override
	public void generateItemModels(final ItemModelGenerators generators) {
		// A block's item is shown as its first look without being asked for.
	}

	private static void addBlock(final BlockModelGenerators generators, final Block block) {
		addLooks(generators, block, look -> LAYERED.contains(block)
				? ModelTemplates.CUBE_COLUMN.createWithSuffix(block, suffix(look),
						TextureMapping.column(side(block, look), end(block, look)), generators.modelOutput)
				: ModelTemplates.CUBE_ALL.createWithSuffix(block, suffix(look),
						TextureMapping.cube(side(block, look)), generators.modelOutput));
	}

	/** The block of a cut, unless it is the rock itself, and its stairs, slab and wall. */
	private static void addCut(
			final BlockModelGenerators generators, final WorkedStone.Cut cut, final Block rock) {
		Block block = cut.block();

		if (block != rock) {
			addBlock(generators, block);
		}

		generators.blockStateOutput.accept(BlockModelGenerators.createStairs(cut.stairs(),
				shape(generators, ModelTemplates.STAIRS_INNER, cut.stairs(), block),
				shape(generators, ModelTemplates.STAIRS_STRAIGHT, cut.stairs(), block),
				shape(generators, ModelTemplates.STAIRS_OUTER, cut.stairs(), block)));
		generators.blockStateOutput.accept(BlockModelGenerators.createSlab(cut.slab(),
				shape(generators, ModelTemplates.SLAB_BOTTOM, cut.slab(), block),
				shape(generators, ModelTemplates.SLAB_TOP, cut.slab(), block),
				looks(look -> ModelLocationUtils.getModelLocation(block, suffix(look)))));

		cut.wall().ifPresent(wall -> {
			generators.blockStateOutput.accept(BlockModelGenerators.createWall(wall,
					shape(generators, ModelTemplates.WALL_POST, wall, block),
					shape(generators, ModelTemplates.WALL_LOW_SIDE, wall, block),
					shape(generators, ModelTemplates.WALL_TALL_SIDE, wall, block)));
			generators.registerSimpleItemModel(wall, ModelTemplates.WALL_INVENTORY.create(
					wall, shapeTextures(block, 0), generators.modelOutput));
		});
	}

	/** One part of a stair, slab or wall, in every look of the block it is cut from. */
	private static MultiVariant shape(
			final BlockModelGenerators generators, final ModelTemplate template,
			final Block shape, final Block block) {
		return looks(look -> template.createWithSuffix(
				shape, suffix(look), shapeTextures(block, look), generators.modelOutput));
	}

	private static TextureMapping shapeTextures(final Block block, final int look) {
		return new TextureMapping()
				.put(TextureSlot.SIDE, side(block, look))
				.put(TextureSlot.TOP, end(block, look))
				.put(TextureSlot.BOTTOM, end(block, look))
				.put(TextureSlot.WALL, side(block, look));
	}

	private static void addLooks(
			final BlockModelGenerators generators, final Block block, final IntFunction<Identifier> model) {
		generators.blockStateOutput.accept(MultiVariantGenerator.dispatch(block, looks(model)));
	}

	private static MultiVariant looks(final IntFunction<Identifier> model) {
		return BlockModelGenerators.variants(IntStream.range(0, LOOKS)
				.mapToObj(look -> BlockModelGenerators.plainModel(model.apply(look)))
				.toArray(Variant[]::new));
	}

	private static Identifier oreModel(
			final BlockModelGenerators generators, final Block block, final Ore ore,
			final Material side, final Material end, final int look) {
		TextureMapping textures = new TextureMapping()
				.put(TextureSlot.SIDE, side)
				.put(TextureSlot.END, end)
				.put(ORE, new Material(Terramax.id("block/ore/" + ore.id() + suffix(look))));

		return ORE_IN_ROCK.create(
				ModelLocationUtils.getModelLocation(block, suffix(look)), textures, generators.modelOutput);
	}

	private static Material side(final Block rock, final int look) {
		return TextureMapping.getBlockTexture(rock, suffix(look));
	}

	private static Material end(final Block rock, final int look) {
		return LAYERED.contains(rock)
				? TextureMapping.getBlockTexture(rock, "_top" + suffix(look)) : side(rock, look);
	}

	/** The first look goes by the name alone, which is where the game finds the item's. */
	private static String suffix(final int look) {
		return look == 0 ? "" : "_" + look;
	}
}
