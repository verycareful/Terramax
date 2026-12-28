package com.fury.terramax.client.datagen;

import com.fury.terramax.block.TerramaxBlocks;

import java.util.List;
import java.util.stream.IntStream;

import net.fabricmc.fabric.api.client.datagen.v1.provider.FabricModelProvider;
import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;

import net.minecraft.client.data.models.BlockModelGenerators;
import net.minecraft.client.data.models.ItemModelGenerators;
import net.minecraft.client.data.models.blockstates.MultiVariantGenerator;
import net.minecraft.client.data.models.model.ModelTemplates;
import net.minecraft.client.data.models.model.TextureMapping;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;

/**
 * Gives every block several looks, of which each place in the world gets one at random.
 *
 * <p>The looks of a block share their edges, so that patterns run on from one block to the next.
 * Turning a look would break that, so none is turned.
 */
public class ModelProvider extends FabricModelProvider {
	private static final int LOOKS = 4;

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
	}

	@Override
	public void generateItemModels(final ItemModelGenerators generators) {
		// A block's item is shown as its first look without being asked for.
	}

	private static void addBlock(final BlockModelGenerators generators, final Block block) {
		Variant[] looks = IntStream.range(0, LOOKS)
				.mapToObj(look -> BlockModelGenerators.plainModel(model(generators, block, look)))
				.toArray(Variant[]::new);
		generators.blockStateOutput.accept(
				MultiVariantGenerator.dispatch(block, BlockModelGenerators.variants(looks)));
	}

	private static Identifier model(final BlockModelGenerators generators, final Block block, final int look) {
		String suffix = look == 0 ? "" : "_" + look;
		Material side = TextureMapping.getBlockTexture(block, suffix);

		if (LAYERED.contains(block)) {
			Material end = TextureMapping.getBlockTexture(block, "_top" + suffix);

			return ModelTemplates.CUBE_COLUMN.createWithSuffix(
					block, suffix, TextureMapping.column(side, end), generators.modelOutput);
		}

		return ModelTemplates.CUBE_ALL.createWithSuffix(
				block, suffix, TextureMapping.cube(side), generators.modelOutput);
	}
}
