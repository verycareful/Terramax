// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.data.worldgen.features.CaveFeatures;
import net.minecraft.data.worldgen.placement.PlacementUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.placement.BiomeFilter;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.InSquarePlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.placement.SurfaceRelativeThresholdFilter;

/** Where Terramax places features that vanilla's own rules would put wrong on its ground. */
public final class TerramaxPlacements {
	/**
	 * Vanilla's geode, kept under the ground. Vanilla places it anywhere up to a fixed height, and
	 * the floor of the sea or of a deep basin can lie lower than that.
	 */
	public static final ResourceKey<PlacedFeature> AMETHYST_GEODE =
			ResourceKey.create(Registries.PLACED_FEATURE, Terramax.id("amethyst_geode"));

	/** Chunks per geode, and the heights it is placed between, as in vanilla. */
	private static final int GEODE_RARITY = 24;
	private static final int GEODE_ABOVE_BOTTOM = 6;
	private static final int GEODE_TOP = 30;

	/** Blocks a geode can reach up from where it is placed. */
	private static final int GEODE_REACH = 16;

	private TerramaxPlacements() {
	}

	public static void bootstrap(final BootstrapContext<PlacedFeature> context) {
		PlacementUtils.register(context, AMETHYST_GEODE,
				context.lookup(Registries.FEATURE).getOrThrow(CaveFeatures.AMETHYST_GEODE),
				RarityFilter.onAverageOnceEvery(GEODE_RARITY),
				InSquarePlacement.spread(),
				HeightRangePlacement.uniform(
						VerticalAnchor.aboveBottom(GEODE_ABOVE_BOTTOM), VerticalAnchor.absolute(GEODE_TOP)),
				SurfaceRelativeThresholdFilter.of(
						Heightmap.Types.OCEAN_FLOOR_WG, Integer.MIN_VALUE, -GEODE_REACH),
				BiomeFilter.biome());
	}
}
