package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.DeferredOrigin;
import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keeps the search for a Terramax world's origin out of loading the world. */
@Mixin(ChunkGenerator.class)
abstract class ChunkGeneratorMixin {
	@Shadow
	@Final
	protected BiomeSource biomeSource;

	@Shadow
	public abstract ChunkPos getOrigin(RandomState randomState);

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
