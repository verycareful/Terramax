// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.core.world.StartChoice;
import com.fury.terramax.worldgen.FallingWater;
import com.fury.terramax.worldgen.FilledHeight;
import com.fury.terramax.worldgen.FrostLayer;
import com.fury.terramax.worldgen.TerrainColumns;
import com.fury.terramax.worldgen.TerrainFunction;
import com.fury.terramax.worldgen.TerrainSource;
import com.fury.terramax.worldgen.TerramaxBiomeSource;
import com.fury.terramax.worldgen.TerramaxFluids;

import com.google.common.base.Suppliers;

import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Supplier;

import net.minecraft.core.Holder;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;
import net.minecraft.world.level.levelgen.densityfunction.DensityVolume;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * What a Terramax world needs from its generator that no data file can set: water in rivers and
 * lakes, the lava level, a start where the player wants it, snow and ice on top of the ground, falls that
 * run, and no work on the empty air above it.
 */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class NoiseBasedChunkGeneratorMixin {
	/** The world's terrain version, or empty if this is not a Terramax world. */
	@Unique
	private Supplier<OptionalInt> terramax$generationVersion = OptionalInt::empty;

	/** Where the world's player wanted to start. */
	@Unique
	private StartChoice terramax$start = StartChoice.DEFAULT;

	@Inject(method = "<init>", at = @At("TAIL"))
	private void terramax$recogniseTerramax(
			final BiomeSource biomeSource, final Holder<NoiseGeneratorSettings> settings,
			final CallbackInfo callback) {
		if (biomeSource instanceof TerramaxBiomeSource source) {
			terramax$start = source.start();
			// The settings may not be bound yet while the world is still loading.
			terramax$generationVersion = Suppliers.memoize(() ->
					TerrainFunction.generationVersionOf(settings.value().noiseRouter().finalDensity()));
		}
	}

	@Inject(method = "getOrigin", at = @At("HEAD"), cancellable = true)
	private void terramax$startWhereWanted(
			final RandomState randomState, final CallbackInfoReturnable<ChunkPos> callback) {
		terramax$columns(randomState).flatMap(columns -> columns.spawn(terramax$start))
				.ifPresent(callback::setReturnValue);
	}

	@ModifyArg(method = {"createNoiseChunk", "iterateNoiseColumn"}, at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;<init>(Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/Beardifier;Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;)V"))
	private Aquifer.FluidPicker terramax$fillRiversAndLakes(
			final RandomState randomState, final Beardifier beardifier, final NoiseGeneratorSettings settings,
			final Aquifer.FluidPicker fluidPicker, final Blender blender, final DensityVolume volume) {
		return terramax$columns(randomState)
				.<Aquifer.FluidPicker>map(columns -> new TerramaxFluids(columns, settings))
				.orElse(fluidPicker);
	}

	@ModifyArg(method = "createNoiseChunk", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/levelgen/NoiseChunk;<init>(Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/Beardifier;Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/world/level/levelgen/Aquifer$FluidPicker;Lnet/minecraft/world/level/levelgen/blending/Blender;Lnet/minecraft/world/level/levelgen/densityfunction/DensityVolume;)V"))
	private DensityVolume terramax$skipEmptyAir(
			final RandomState randomState, final Beardifier beardifier, final NoiseGeneratorSettings settings,
			final Aquifer.FluidPicker fluidPicker, final Blender blender, final DensityVolume volume) {
		// Blending with chunks from an older version can raise ground anywhere.
		if (!blender.isEmpty()) {
			return volume;
		}

		return terramax$columns(randomState)
				.map(columns -> FilledHeight.trim(volume, columns, settings.seaLevel(),
						((BeardifierAccessor) beardifier).terramax$affectedBox()))
				.orElse(volume);
	}

	/** Runs while this thread still remembers the chunk's columns. */
	@Inject(method = "buildSurface", at = @At("TAIL"))
	private void terramax$finishSurface(
			final ChunkAccess chunk, final NoiseChunk noiseChunk, final RandomState randomState,
			final BiomeManager biomeManager, final Set<Holder<Biome>> possibleBiomes,
			final MaterialRule materialRule, final CallbackInfo callback) {
		terramax$columns(randomState).ifPresent(columns -> {
			FrostLayer.lay(chunk, columns);
			FallingWater.finish(chunk, columns);
		});
	}

	@Unique
	private Optional<TerrainColumns> terramax$columns(final RandomState randomState) {
		OptionalInt version = terramax$generationVersion.get();

		return version.isPresent()
				? Optional.of(((TerrainSource) (Object) randomState).terramax$columns(version.getAsInt()))
				: Optional.empty();
	}
}
