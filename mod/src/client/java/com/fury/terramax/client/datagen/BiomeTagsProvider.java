// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.biome.TerramaxBiomes;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;

/** Lets vanilla's underground structures generate under Terramax's own biomes. */
public class BiomeTagsProvider extends FabricTagsProvider<Biome> {
	public BiomeTagsProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.BIOME, registries);
	}

	@Override
	protected void addTags(final HolderLookup.Provider registries) {
		builder(BiomeTags.IS_OVERWORLD).add(TerramaxBiomes.STEPPE);
		builder(BiomeTags.HAS_MINESHAFT).add(TerramaxBiomes.STEPPE);
	}
}
