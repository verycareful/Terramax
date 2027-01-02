// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerramaxStructures;

import java.util.function.Predicate;

import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.levelgen.structure.Structure;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Spares a structure that fits every biome of a Terramax world the biome, which needs solved ground. */
@Mixin(Structure.GenerationContext.class)
abstract class StructureGenerationContextMixin {
	@Shadow
	@Final
	private BiomeSource biomeSource;

	@Shadow
	@Final
	private Predicate<Holder<Biome>> validBiome;

	@Inject(method = "isValidBiome", at = @At("HEAD"), cancellable = true)
	private void terramax$fitsAnywhere(
			final Structure.GenerationStub stub, final CallbackInfoReturnable<Boolean> callback) {
		if (TerramaxStructures.fitsEveryBiome(validBiome, biomeSource)) {
			callback.setReturnValue(true);
		}
	}
}
