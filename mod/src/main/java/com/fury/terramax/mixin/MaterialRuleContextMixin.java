// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import com.fury.terramax.worldgen.TerrainColumns;
import com.fury.terramax.worldgen.TerrainSource;

import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Lets a material rule reach its world's terrain from the context it is compiled in. */
@Mixin(MaterialRuleContext.class)
abstract class MaterialRuleContextMixin implements TerrainSource {
	@Shadow
	@Final
	private RandomState randomState;

	@Override
	public TerrainColumns terramax$columns(final int generationVersion) {
		return ((TerrainSource) (Object) randomState).terramax$columns(generationVersion);
	}
}
