// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerrainColumns;
import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps water and bare ground in a Terramax world as they were generated. The game would freeze
 * water by the biome's one temperature, which puts ice on every high lake in the tropics, and pile
 * up snow that never melts on high meadows.
 */
@Mixin(ServerLevel.class)
abstract class ServerLevelMixin {
	@Shadow
	public abstract ServerChunkCache getChunkSource();

	@ModifyExpressionValue(method = "tickPrecipitation", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean terramax$leaveWaterAlone(final boolean freezes) {
		return freezes
				&& !(getChunkSource().getGenerator().getBiomeSource() instanceof TerramaxBiomeSource);
	}

	@WrapOperation(method = "tickPrecipitation", at = @At(value = "INVOKE",
			target = "Lnet/minecraft/world/level/biome/Biome;shouldSnow(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;)Z"))
	private boolean terramax$settleSnowWhereItLasts(
			final Biome biome, final LevelReader level, final BlockPos pos, final Operation<Boolean> original) {
		return original.call(biome, level, pos)
				&& TerrainColumns.of((ServerLevel) (Object) this)
						.map(columns -> columns.world().terrain().snowSettlesAt(
								pos.getX(), pos.getZ(), TerrainColumns.middleOf(pos.getY())))
						.orElse(true);
	}
}
