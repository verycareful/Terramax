// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;

/** Registers the types that saved worlds and data files refer to by name. */
public final class TerramaxWorldgen {
	private TerramaxWorldgen() {
	}

	public static void register() {
		for (TerrainFunction.Field field : TerrainFunction.Field.values()) {
			Registry.register(BuiltInRegistries.DENSITY_FUNCTION_TYPE, Terramax.id(field.id()), field.codec());
		}

		Registry.register(BuiltInRegistries.MATERIAL_RULE_TYPE, Terramax.id("cover"), CoverRule.CODEC);
		Registry.register(BuiltInRegistries.MATERIAL_RULE_TYPE, Terramax.id("rock"), RockRule.CODEC);
		Registry.register(BuiltInRegistries.BIOME_SOURCE, Terramax.id("tectonic"), TerramaxBiomeSource.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, Terramax.id("buried_ore"), BuriedOreFeature.CODEC);
		Registry.register(
				BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, Terramax.id("folded_range"), FoldedRangePlacement.CODEC);
		Registry.register(
				BuiltInRegistries.PLACEMENT_MODIFIER_TYPE, Terramax.id("high_ground"), HighGroundPlacement.CODEC);
	}
}
