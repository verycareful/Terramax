// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import java.util.concurrent.CompletableFuture;

import com.fury.terramax.biome.TerramaxBiomes;
import com.fury.terramax.worldgen.TerramaxFeatures;
import com.fury.terramax.worldgen.TerramaxPlacements;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;

/**
 * Emits Terramax's biome definitions, and the feature placements they use, to
 * {@code data/terramax/worldgen/}.
 *
 * <p>Only Terramax's own keys are added. {@code entries.addAll} would re-emit
 * every vanilla biome alongside them.
 */
public class BiomeProvider extends FabricDynamicRegistryProvider {
	public BiomeProvider(final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void configure(final HolderLookup.Provider registries, final Entries entries) {
		entries.add(registries.lookupOrThrow(Registries.FEATURE), TerramaxFeatures.SLATE);
		entries.add(registries.lookupOrThrow(Registries.FEATURE), TerramaxFeatures.ORE_QUARTZ);
		entries.add(registries.lookupOrThrow(Registries.PLACED_FEATURE), TerramaxPlacements.AMETHYST_GEODE);
		entries.add(registries.lookupOrThrow(Registries.PLACED_FEATURE), TerramaxPlacements.SLATE);
		entries.add(registries.lookupOrThrow(Registries.PLACED_FEATURE), TerramaxPlacements.ORE_QUARTZ);
		TerramaxPlacements.HIGH_ORES.forEach(ore ->
				entries.add(registries.lookupOrThrow(Registries.PLACED_FEATURE), ore.key()));
		entries.add(registries.lookupOrThrow(Registries.BIOME), TerramaxBiomes.STEPPE);
	}

	@Override
	public String getName() {
		return "Terramax Biomes";
	}
}
