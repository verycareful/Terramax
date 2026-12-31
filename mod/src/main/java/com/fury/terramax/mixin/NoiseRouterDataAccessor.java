// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.levelgen.NoiseRouterData;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Reaches the caves of vanilla's overworld. */
@Mixin(NoiseRouterData.class)
public interface NoiseRouterDataAccessor {
	/** Density of the rock deep under a surface whose own density is given. */
	@Invoker("underground")
	static DensityFunction terramax$underground(
			final HolderGetter<DensityFunction> functions, final HolderGetter<NormalNoise> noises,
			final DensityFunction surfaceDensity) {
		throw new AssertionError();
	}
}
