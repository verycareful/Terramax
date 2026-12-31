// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.biome;

import com.fury.terramax.Terramax;

import java.util.Set;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.carver.WorldCarver;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * The list of biomes Terramax adds.
 *
 * <p>Adding a biome means adding a key and its name here, a factory method in
 * {@link BiomeFactory}, and its rows in {@code core}'s table of biomes.
 */
public final class TerramaxBiomes {
	public static final ResourceKey<Biome> STEPPE = key("steppe");

	/** The names of all of them. A name not among these is a vanilla biome's. */
	public static final Set<String> NAMES = Set.of(STEPPE.identifier().getPath());

	private TerramaxBiomes() {
	}

	public static void bootstrap(final BootstrapContext<Biome> context) {
		HolderGetter<PlacedFeature> placedFeatures = context.lookup(Registries.PLACED_FEATURE);
		HolderGetter<WorldCarver> carvers = context.lookup(Registries.CARVER);

		context.register(STEPPE, BiomeFactory.steppe(placedFeatures, carvers));
	}

	private static ResourceKey<Biome> key(final String name) {
		return ResourceKey.create(Registries.BIOME, Terramax.id(name));
	}
}
