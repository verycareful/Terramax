// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerrainColumns;
import com.fury.terramax.worldgen.TerrainSource;

import net.minecraft.world.level.levelgen.RandomState;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lets a density function reach its world's terrain from the context it is compiled in. */
@Mixin(targets = "net.minecraft.world.level.levelgen.RandomState$1")
abstract class CompileContextMixin implements TerrainSource {
	@Shadow
	@Final
	RandomState this$0;

	@Override
	public TerrainColumns terramax$columns(final int generationVersion) {
		return ((TerrainSource) (Object) this$0).terramax$columns(generationVersion);
	}
}
