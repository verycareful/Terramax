// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.world.DimensionBounds;

import java.util.Optional;

import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.data.worldgen.biome.OverworldBiomes;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TimelineTags;
import net.minecraft.util.ARGB;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.attribute.AmbientSounds;
import net.minecraft.world.attribute.BackgroundMusic;
import net.minecraft.world.attribute.BedRule;
import net.minecraft.world.attribute.EnvironmentAttributeMap;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.dimension.DimensionType;

/** The dimension Terramax's terrain needs: vanilla's overworld in everything but height. */
public final class TerramaxDimensionTypes {
	public static final ResourceKey<DimensionType> OVERWORLD =
			ResourceKey.create(Registries.DIMENSION_TYPE, Terramax.id("overworld"));

	private TerramaxDimensionTypes() {
	}

	public static void bootstrap(final BootstrapContext<DimensionType> context) {
		context.register(OVERWORLD, new DimensionType(
				false,
				true,
				false,
				false,
				1.0,
				DimensionBounds.MIN_Y,
				DimensionBounds.HEIGHT,
				DimensionBounds.HEIGHT,
				context.lookup(Registries.BLOCK).getOrThrow(BlockTags.INFINIBURN_OVERWORLD),
				0.0F,
				new DimensionType.MonsterSettings(UniformInt.of(0, 7), 0),
				DimensionType.Skybox.OVERWORLD,
				CardinalLighting.Type.DEFAULT,
				vanillaOverworldAttributes(),
				context.lookup(Registries.TIMELINE).getOrThrow(TimelineTags.IN_OVERWORLD),
				Optional.of(context.lookup(Registries.WORLD_CLOCK).getOrThrow(WorldClocks.OVERWORLD))));
	}

	/** The values of vanilla's own overworld, which its bootstrap builds in place. */
	private static EnvironmentAttributeMap vanillaOverworldAttributes() {
		return EnvironmentAttributeMap.builder()
				.set(EnvironmentAttributes.FOG_COLOR, ARGB.vector3fFromRGB24(0xFFC0D8FF))
				.set(EnvironmentAttributes.SKY_COLOR,
						ARGB.vector3fFromRGB24(OverworldBiomes.calculateSkyColor(0.8F)))
				.set(EnvironmentAttributes.AMBIENT_LIGHT_COLOR, ARGB.vector3fFromRGB24(0xFF0A0A0A))
				.set(EnvironmentAttributes.CLOUD_COLOR, ARGB.vector4fFromARGB32(ARGB.white(0.8F)))
				.set(EnvironmentAttributes.CLOUD_HEIGHT, 192.33F)
				.set(EnvironmentAttributes.BACKGROUND_MUSIC, BackgroundMusic.OVERWORLD)
				.set(EnvironmentAttributes.BED_RULE, BedRule.CAN_SLEEP_WHEN_DARK)
				.set(EnvironmentAttributes.STRAW_BED_RULE, BedRule.DESTROY_ON_LEAVE)
				.set(EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, false)
				.set(EnvironmentAttributes.NETHER_PORTAL_SPAWNS_PIGLINS, true)
				.set(EnvironmentAttributes.AMBIENT_SOUNDS, AmbientSounds.LEGACY_CAVE_SETTINGS)
				.build();
	}
}
