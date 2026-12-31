// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.mixin;

import com.fury.terramax.client.loading.LandLoadingScreen;
import com.fury.terramax.worldgen.TerramaxBiomeSource;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.WorldStem;
import net.minecraft.world.level.dimension.LevelStem;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** Shows Terramax's loading screen while one of its worlds is opened. Other worlds keep the game's own. */
@Mixin(Minecraft.class)
abstract class MinecraftMixin {
	@ModifyExpressionValue(method = "doWorldLoad", at = @At(value = "NEW",
			target = "(Lnet/minecraft/client/multiplayer/LevelLoadTracker;Lnet/minecraft/client/gui/screens/LevelLoadingScreen$Reason;)Lnet/minecraft/client/gui/screens/LevelLoadingScreen;"))
	private LevelLoadingScreen terramax$showLand(
			final LevelLoadingScreen original, @Local(argsOnly = true) final WorldStem worldStem,
			@Local final LevelLoadTracker loadTracker) {
		return terramax$isTerramax(worldStem) ? new LandLoadingScreen(loadTracker) : original;
	}

	@Unique
	private static boolean terramax$isTerramax(final WorldStem worldStem) {
		LevelStem overworld = worldStem.registries().compositeAccess()
				.lookupOrThrow(Registries.LEVEL_STEM).getValue(LevelStem.OVERWORLD);

		return overworld != null && overworld.generator().getBiomeSource() instanceof TerramaxBiomeSource;
	}
}
