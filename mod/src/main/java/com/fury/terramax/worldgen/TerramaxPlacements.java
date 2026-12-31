// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.world.DimensionBounds;

import java.util.List;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.data.worldgen.features.CaveFeatures;
import net.minecraft.data.worldgen.features.OreFeatures;
import net.minecraft.data.worldgen.placement.PlacementUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.VerticalAnchor;
import net.minecraft.world.level.levelgen.feature.Feature;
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

	/** Blobs of slate in the shale of folded ranges. */
	public static final ResourceKey<PlacedFeature> SLATE =
			ResourceKey.create(Registries.PLACED_FEATURE, Terramax.id("slate"));

	/**
	 * Quartz in the old rock that stands above the sea. The same rock lies deep under nearly all land,
	 * where digging would find it anywhere.
	 */
	public static final ResourceKey<PlacedFeature> ORE_QUARTZ =
			ResourceKey.create(Registries.PLACED_FEATURE, Terramax.id("ore_quartz"));

	/**
	 * Vanilla's ores in the mountains that rise over the heights it gives them, in the order every biome
	 * has them. Redstone and diamond are left out: they stay deep, so that digging down is worth it.
	 */
	public static final List<HighOre> HIGH_ORES = List.of(
			new HighOre(key("ore_coal_high"), OreFeatures.ORE_COAL, 136, 7),
			new HighOre(key("ore_iron_high"), OreFeatures.ORE_IRON, 308, 4),
			new HighOre(key("ore_copper_high"), OreFeatures.ORE_COPPPER_SMALL, 80, 10),
			new HighOre(key("ore_gold_high"), OreFeatures.ORE_GOLD, 32, 60),
			new HighOre(key("ore_lapis_high"), OreFeatures.ORE_LAPIS, 64, 80),
			new HighOre(key("ore_emerald_high"), OreFeatures.ORE_EMERALD, 356, 10));

	/** Chunks per geode, and the heights it is placed between, as in vanilla. */
	private static final int GEODE_RARITY = 24;
	private static final int GEODE_ABOVE_BOTTOM = 6;
	private static final int GEODE_TOP = 30;

	/** Blocks a geode can reach up from where it is placed. */
	private static final int GEODE_REACH = 16;

	/** Most blocks between a blob of slate and the surface. */
	private static final int SLATE_DEPTH = 200;

	/** Blocks of height for each vein of quartz in a chunk. */
	private static final int QUARTZ_SPACING = 96;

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
		PlacementUtils.register(context, SLATE,
				context.lookup(Registries.FEATURE).getOrThrow(TerramaxFeatures.SLATE),
				InSquarePlacement.spread(), new FoldedRangePlacement(SLATE_DEPTH), BiomeFilter.biome());
		PlacementUtils.register(context, ORE_QUARTZ,
				context.lookup(Registries.FEATURE).getOrThrow(TerramaxFeatures.ORE_QUARTZ),
				new HighGroundPlacement(DimensionBounds.SEA_LEVEL, QUARTZ_SPACING), BiomeFilter.biome());
		HIGH_ORES.forEach(ore -> PlacementUtils.register(context, ore.key(),
				context.lookup(Registries.FEATURE).getOrThrow(ore.vein()),
				new HighGroundPlacement(ore.fromY(), ore.spacing()), BiomeFilter.biome()));
	}

	/**
	 * An ore in high ground.
	 *
	 * @param fromY   where vanilla's own veins of it thin out
	 * @param spacing blocks of height for each vein in a chunk
	 */
	public record HighOre(ResourceKey<PlacedFeature> key, ResourceKey<Feature> vein, int fromY, int spacing) {
	}

	private static ResourceKey<PlacedFeature> key(final String name) {
		return ResourceKey.create(Registries.PLACED_FEATURE, Terramax.id(name));
	}
}
