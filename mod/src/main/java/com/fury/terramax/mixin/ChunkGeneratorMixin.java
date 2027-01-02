// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.DeferredOrigin;
import com.fury.terramax.worldgen.FrostLayer;
import com.fury.terramax.worldgen.StructureSearch;
import com.fury.terramax.worldgen.TerramaxBiomeSource;
import com.fury.terramax.worldgen.TerramaxStructures;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import com.google.common.base.Suppliers;
import com.mojang.datafixers.util.Pair;

import java.util.List;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.HolderSet;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelReader;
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
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.placement.ConcentricRingsStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacement;

import org.jspecify.annotations.Nullable;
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
 * Gives a Terramax world the features and structures that fit its ground, keeps the search for its
 * origin out of loading it, and lets no search for a structure hold the server up.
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

	/** See {@link TerramaxStructures#fitting}. */
	@ModifyArg(method = "createState", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;createForNormal(Lnet/minecraft/world/level/levelgen/RandomState;JLnet/minecraft/world/level/ChunkPos;Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/core/HolderLookup;)Lnet/minecraft/world/level/chunk/ChunkGeneratorStructureState;"))
	private HolderLookup<StructureSet> terramax$keepFittingStructures(final HolderLookup<StructureSet> structureSets) {
		return biomeSource instanceof TerramaxBiomeSource
				&& structureSets instanceof HolderLookup.RegistryLookup<StructureSet> lookup
				? TerramaxStructures.fitting(lookup) : structureSets;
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

	/** See {@link TerramaxStructures#sticksOut}. */
	@ModifyExpressionValue(method = "tryGenerateStructure", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/levelgen/structure/Structure;generate(Lnet/minecraft/core/Holder;Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/core/RegistryAccess;Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/world/level/biome/BiomeSource;Lnet/minecraft/world/level/biome/Climate$Sampler;Lnet/minecraft/world/level/levelgen/RandomState;Lnet/minecraft/world/level/levelgen/structure/templatesystem/StructureTemplateManager;JLnet/minecraft/world/level/ChunkPos;ILnet/minecraft/world/level/LevelHeightAccessor;Ljava/util/function/Predicate;)Lnet/minecraft/world/level/levelgen/structure/StructureStart;"))
	private StructureStart terramax$leaveOutWhatSticksOut(
			final StructureStart start, @Local(argsOnly = true) final StructureSet.StructureSelectionEntry selected,
			@Local(argsOnly = true) final RandomState randomState) {
		return start.isValid() && TerramaxStructures.sticksOut(selected.structure(), start, biomeSource, randomState)
				? StructureStart.INVALID_START : start;
	}

	@WrapMethod(method = "findNearestMapStructure")
	private @Nullable Pair<BlockPos, Holder<Structure>> terramax$searchWithDeadline(
			final ServerLevel level, final HolderSet<Structure> wanted, final BlockPos origin, final int radius,
			final boolean createReference, final Operation<Pair<BlockPos, Holder<Structure>>> original) {
		try (StructureSearch search = StructureSearch.open(level, origin)) {
			return original.call(level, wanted, origin, radius, createReference);
		}
	}

	/**
	 * A stronghold is known by its place in the rings alone. Loading its chunk to make sure, as the
	 * game does, would solve the ground there while the server waits. Any other structure is looked
	 * for only where {@link StructureSearch} has the ground ready.
	 */
	@WrapMethod(method = "getStructureGeneratingAt")
	private static @Nullable Pair<BlockPos, Holder<Structure>> terramax$locateOnReadyGround(
			final Set<Holder<Structure>> structures, final LevelReader level,
			final StructureManager structureManager, final boolean createReference,
			final StructurePlacement placement, final ChunkPos chunk,
			final Operation<Pair<BlockPos, Holder<Structure>>> original) {
		if (!createReference && placement instanceof ConcentricRingsStructurePlacement
				&& level instanceof ServerLevel server) {
			BiomeSource source = server.getChunkSource().getGenerator().getBiomeSource();

			for (Holder<Structure> structure : structures) {
				if (TerramaxStructures.fitsEveryBiome(structure.value(), source)) {
					return Pair.of(placement.getLocatePos(chunk), structure);
				}
			}
		}

		StructureSearch search = StructureSearch.current();

		if (search == null) {
			return original.call(structures, level, structureManager, createReference, placement, chunk);
		}

		if (!placement.applyAdditionalChunkRestrictions(chunk.x(), chunk.z(), ((ServerLevel) level).getSeed())) {
			return null;
		}

		Set<Holder<Structure>> possible = structures.stream()
				.filter(structure -> search.mayStandAt(structure.value(), chunk)).collect(Collectors.toSet());

		return possible.isEmpty() ? null
				: original.call(possible, level, structureManager, createReference, placement, chunk);
	}
}
