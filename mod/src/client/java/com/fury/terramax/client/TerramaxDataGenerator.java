// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client;

import com.fury.terramax.biome.TerramaxBiomes;
import com.fury.terramax.client.datagen.BiomeProvider;
import com.fury.terramax.client.datagen.BiomeTagsProvider;
import com.fury.terramax.client.datagen.BlockLootProvider;
import com.fury.terramax.client.datagen.BlockTagsProvider;
import com.fury.terramax.client.datagen.ItemTagsProvider;
import com.fury.terramax.client.datagen.ModelProvider;
import com.fury.terramax.client.datagen.OreFeatureProvider;
import com.fury.terramax.client.datagen.OreRecipeProvider;
import com.fury.terramax.client.datagen.StoneRecipeProvider;
import com.fury.terramax.client.datagen.WorldPresetTagsProvider;
import com.fury.terramax.client.datagen.WorldgenProvider;
import com.fury.terramax.worldgen.TerramaxDimensionTypes;
import com.fury.terramax.worldgen.TerramaxFeatures;
import com.fury.terramax.worldgen.TerramaxPlacements;
import com.fury.terramax.worldgen.TerramaxWorldPresets;

import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;

import net.minecraft.core.RegistrySetBuilder;
import net.minecraft.core.registries.Registries;

public class TerramaxDataGenerator implements DataGeneratorEntrypoint {
	@Override
	public void onInitializeDataGenerator(final FabricDataGenerator fabricDataGenerator) {
		FabricDataGenerator.Pack pack = fabricDataGenerator.createPack();

		pack.addProvider(BiomeProvider::new);
		pack.addProvider(BiomeTagsProvider::new);
		pack.addProvider(BlockLootProvider::new);
		pack.addProvider(BlockTagsProvider::new);
		pack.addProvider(ItemTagsProvider::new);
		pack.addProvider(ModelProvider::new);
		pack.addProvider(OreFeatureProvider::new);
		pack.addProvider(OreRecipeProvider::new);
		pack.addProvider(StoneRecipeProvider::new);
		pack.addProvider(WorldgenProvider::new);
		pack.addProvider(WorldPresetTagsProvider::new);
	}

	@Override
	public void buildRegistry(final RegistrySetBuilder registryBuilder) {
		registryBuilder.add(Registries.FEATURE, TerramaxFeatures::bootstrap);
		registryBuilder.add(Registries.PLACED_FEATURE, TerramaxPlacements::bootstrap);
		registryBuilder.add(Registries.BIOME, TerramaxBiomes::bootstrap);
		registryBuilder.add(Registries.DIMENSION_TYPE, TerramaxDimensionTypes::bootstrap);
		registryBuilder.add(Registries.WORLD_PRESET, TerramaxWorldPresets::bootstrap);
	}
}
