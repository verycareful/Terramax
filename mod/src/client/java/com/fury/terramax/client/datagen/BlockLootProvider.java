package com.fury.terramax.client.datagen;

import com.fury.terramax.block.TerramaxBlocks;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricBlockLootSubProvider;

import net.minecraft.core.HolderLookup;

/** Every block drops itself. */
public class BlockLootProvider extends FabricBlockLootSubProvider {
	public BlockLootProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	public void generate() {
		TerramaxBlocks.ROCKS.forEach(this::dropSelf);
		dropSelf(TerramaxBlocks.DESERT_GRAVEL);
	}
}
