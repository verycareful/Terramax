// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.Terramax;

import java.util.Map;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.BootstrapContext;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.biome.TheEndBiomeSource;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPreset;

/** The world types Terramax adds to the world creation screen. */
public final class TerramaxWorldPresets {
	public static final ResourceKey<WorldPreset> TECTONIC =
			ResourceKey.create(Registries.WORLD_PRESET, Terramax.id("tectonic"));

	private TerramaxWorldPresets() {
	}

	public static void bootstrap(final BootstrapContext<WorldPreset> context) {
		context.register(TECTONIC, new WorldPreset(Map.of(
				LevelStem.OVERWORLD, overworld(context),
				LevelStem.NETHER, nether(context),
				LevelStem.END, end(context))));
	}

	/**
	 * The noise settings are written inline rather than registered under a name.
	 *
	 * <p>A world saves a name as a name, which would then mean whatever a later version of the
	 * mod ships. Inline, the world saves the settings whole, generation version included.
	 */
	private static LevelStem overworld(final BootstrapContext<WorldPreset> context) {
		return new LevelStem(
				context.lookup(Registries.DIMENSION_TYPE).getOrThrow(TerramaxDimensionTypes.OVERWORLD),
				new NoiseBasedChunkGenerator(
						TerramaxBiomeSource.current(
								context.lookup(Registries.BIOME), context.lookup(Registries.PLACED_FEATURE)),
						Holder.direct(TerramaxNoiseSettings.create(context))));
	}

	private static LevelStem nether(final BootstrapContext<WorldPreset> context) {
		HolderGetter<DimensionType> dimensionTypes = context.lookup(Registries.DIMENSION_TYPE);

		return new LevelStem(
				dimensionTypes.getOrThrow(BuiltinDimensionTypes.NETHER),
				new NoiseBasedChunkGenerator(
						MultiNoiseBiomeSource.createFromPreset(
								context.lookup(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
										.getOrThrow(MultiNoiseBiomeSourceParameterLists.NETHER)),
						context.lookup(Registries.NOISE_SETTINGS)
								.getOrThrow(NoiseGeneratorSettings.NETHER)));
	}

	private static LevelStem end(final BootstrapContext<WorldPreset> context) {
		HolderGetter<DimensionType> dimensionTypes = context.lookup(Registries.DIMENSION_TYPE);

		return new LevelStem(
				dimensionTypes.getOrThrow(BuiltinDimensionTypes.END),
				new NoiseBasedChunkGenerator(
						TheEndBiomeSource.create(context.lookup(Registries.BIOME)),
						context.lookup(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.END)));
	}
}
