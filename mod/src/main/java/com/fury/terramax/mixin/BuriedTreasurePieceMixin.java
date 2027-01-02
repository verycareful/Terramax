// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Lets a treasure's chest stand on Terramax's rocks. The game looks for five rocks by name under the
 * beach, and leaves the chest out where there is none of them.
 */
@Mixin(BuriedTreasurePieces.BuriedTreasurePiece.class)
abstract class BuriedTreasurePieceMixin {
	@WrapOperation(method = "postProcess", at = @At(value = "INVOKE", ordinal = 0,
			target = "Lnet/minecraft/world/level/block/state/BlockState;is(Ljava/lang/Object;)Z"))
	private boolean terramax$standOnAnyRock(
			final BlockState below, final Object rock, final Operation<Boolean> original,
			@Local(argsOnly = true) final ChunkGenerator generator) {
		return original.call(below, rock)
				|| generator.getBiomeSource() instanceof TerramaxBiomeSource
				&& below.is(BlockTags.STONE_ORE_REPLACEABLES);
	}
}
