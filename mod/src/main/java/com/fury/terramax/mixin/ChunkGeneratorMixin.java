// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.DeferredOrigin;
import com.fury.terramax.worldgen.FrostLayer;
import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import com.google.common.base.Suppliers;

import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Gives a Terramax world the features its ground can take and no structures, and keeps the search
 * for its origin out of loading it.
 */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
	@Shadow
	@Final
	protected BiomeSource biomeSource;

	@Shadow
	@Final
	@Mutable
	private Function<Holder<Biome>, BiomeGenerationSettings> generationSettingsGetter;

	@Shadow
	@Final
	@Mutable
	private Supplier<List<FeatureSorter.StepFeatureData>> featuresPerStep;

	@Shadow
	public abstract ChunkPos getOrigin(RandomState randomState);

	@Inject(method = "<init>(Lnet/minecraft/world/level/biome/BiomeSource;Ljava/util/function/Function;)V",
			at = @At("TAIL"))
	private void terramax$adaptFeatures(
			final BiomeSource source, final Function<Holder<Biome>, BiomeGenerationSettings> settings,
			final CallbackInfo callback) {
		if (source instanceof TerramaxBiomeSource terramax) {
			generationSettingsGetter = terramax::generationSettingsOf;
			featuresPerStep = Suppliers.memoize(() -> FeatureSorter.buildFeaturesPerStep(
					List.copyOf(terramax.possibleBiomes()),
					biome -> terramax.generationSettingsOf(biome).features(), true));
		}
	}

	@WrapMethod(method = "applyBiomeDecoration")
	private void terramax$growThroughSnow(
			final WorldGenLevel level, final ChunkAccess chunk, final StructureManager structureManager,
			final Operation<Void> original) {
		if (!(biomeSource instanceof TerramaxBiomeSource)) {
			original.call(level, chunk, structureManager);
			return;
		}

		List<FrostLayer.Lifted> snow = FrostLayer.lift(chunk);
		original.call(level, chunk, structureManager);
		FrostLayer.layAgain(chunk, snow);
	}

	/** No structure is fitted to this terrain yet, and one that asks for its height can take minutes. */
	@ModifyArg(method = "createState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;createForNormal(Lnet/minecraft/world/level/levelgen/RandomState;JLnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/core/HolderLookup;)Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;"))
	private HolderLookup<StructureSet> terramax$leaveOutStructures(final HolderLookup<StructureSet> structureSets) {
		return biomeSource instanceof TerramaxBiomeSource
				&& structureSets instanceof HolderLookup.RegistryLookup<StructureSet> lookup
				? lookup.filterElements(set -> false) : structureSets;
	}

	@WrapOperation(method = "createState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/ChunkGenerator;getOrigin(Lnet/minecraft/world/level/levelgen/RandomState;)Lnet/minecraft/world/level/ChunkPos;"))
	private ChunkPos terramax$skipOrigin(
			final ChunkGenerator generator, final RandomState randomState, final Operation<ChunkPos> original) {
		return biomeSource instanceof TerramaxBiomeSource
				? ChunkPos.ZERO
				: original.call(generator, randomState);
	}

	@Inject(method = "createState", at = @At("RETURN"))
	private void terramax$deferOrigin(
			final HolderLookup<StructureSet> structureSets, final RandomState randomState,
			final long legacyLevelSeed, final CallbackInfoReturnable<ChunkGeneratorStructureState> callback) {
		if (biomeSource instanceof TerramaxBiomeSource) {
			((DeferredOrigin) callback.getReturnValue()).terramax$deferOrigin(() -> getOrigin(randomState));
		}
	}
}
