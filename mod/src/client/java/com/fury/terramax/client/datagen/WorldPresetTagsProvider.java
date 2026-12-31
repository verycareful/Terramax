// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.worldgen.TerramaxWorldPresets;

import java.util.concurrent.CompletableFuture;

import net.fabricmc.fabric.api.datagen.v1.FabricPackOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricTagsProvider;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.WorldPresetTags;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/** Lists Terramax's world type on the world creation screen. */
public class WorldPresetTagsProvider extends FabricTagsProvider<WorldPreset> {
	public WorldPresetTagsProvider(
			final FabricPackOutput output, final CompletableFuture<HolderLookup.Provider> registries) {
		super(output, Registries.WORLD_PRESET, registries);
	}

	@Override
	protected void addTags(final HolderLookup.Provider registries) {
		builder(WorldPresetTags.NORMAL).add(TerramaxWorldPresets.TECTONIC);
	}
}
