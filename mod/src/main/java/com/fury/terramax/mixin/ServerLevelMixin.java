package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Keeps water in a Terramax world as it was generated. The game would freeze it by the biome's
 * one temperature, which puts ice on every high lake in the tropics.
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
}
