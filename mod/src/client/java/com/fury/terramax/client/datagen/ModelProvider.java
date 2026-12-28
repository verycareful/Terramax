package com.fury.terramax.client.datagen;

import com.fury.terramax.Terramax;
import com.fury.terramax.block.Ore;
import com.fury.terramax.block.OreBlocks;
import com.fury.terramax.block.TerramaxBlocks;

import java.util.List;
import java.util.Optional;
import java.util.function.IntFunction;
import java.util.stream.IntStream;

import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;

import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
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
 * Turning a look would break that, so none is turned.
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

		Material stone = TextureMapping.getBlockTexture(Blocks.STONE);
		Material deepslate = TextureMapping.getBlockTexture(Blocks.DEEPSLATE);
		Material deepslateEnd = TextureMapping.getBlockTexture(Blocks.DEEPSLATE, "_top");

		for (Ore ore : Ore.values()) {
			addLooks(generators, ore.inStone(),
					look -> oreModel(generators, ore.inStone(), ore, stone, stone, look));
			addLooks(generators, ore.inDeepslate(),
					look -> oreModel(generators, ore.inDeepslate(), ore, deepslate, deepslateEnd, look));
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

	private static void addLooks(
			final BlockModelGenerators generators, final Block block, final IntFunction<Identifier> model) {
		Variant[] looks = IntStream.range(0, LOOKS)
				.mapToObj(look -> BlockModelGenerators.plainModel(model.apply(look)))
				.toArray(Variant[]::new);
		generators.blockStateOutput.accept(
				MultiVariantGenerator.dispatch(block, BlockModelGenerators.variants(looks)));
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
