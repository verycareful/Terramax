// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.worldgen.TerramaxDimensionTypes;
import com.fury.terramax.worldgen.TerramaxWorldPresets;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;

/** Emits the dimension type and the world preset, which carries the noise settings inline. */
public class WorldgenProvider extends FabricDynamicRegistryProvider {
	public WorldgenProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, registries);
	}

	@Override
	protected void configure(final HolderLookup.Provider registries, final Entries entries) {
		entries.add(registries.lookupOrThrow(Registries.DIMENSION_TYPE), TerramaxDimensionTypes.OVERWORLD);
		entries.add(registries.lookupOrThrow(Registries.WORLD_PRESET), TerramaxWorldPresets.TECTONIC);
	}

	@Override
	public String getName() {
		return "Terramax World Generation";
	}
}
