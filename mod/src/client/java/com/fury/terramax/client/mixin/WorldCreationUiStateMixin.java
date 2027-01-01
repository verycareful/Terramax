// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.mixin;

import com.fury.terramax.client.start.StartScreen;
import com.fury.terramax.worldgen.TerramaxWorldPresets;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import java.util.Map;
import java.util.Optional;

import net.minecraft.client.gui.screens.worldselection.PresetEditor;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Puts a screen behind the Customize button for Terramax's world type. The game also asks for it
 * when data packs change, and throws away what was chosen for a type that has none.
 */
@Mixin(WorldCreationUiState.class)
abstract class WorldCreationUiStateMixin {
	@Unique
	private static final PresetEditor TERRAMAX$START = StartScreen::of;

	@WrapOperation(method = {"getPresetEditor", "updatePresetLists"}, at = @At(value = "INVOKE",
			target = "Ljava/util/Map;get(Ljava/lang/Object;)Ljava/lang/Object;"))
	private Object terramax$chooseStart(
			final Map<?, ?> editors, final Object preset, final Operation<Object> original) {
		return preset.equals(Optional.of(TerramaxWorldPresets.TECTONIC))
				? TERRAMAX$START : original.call(editors, preset);
	}
}
