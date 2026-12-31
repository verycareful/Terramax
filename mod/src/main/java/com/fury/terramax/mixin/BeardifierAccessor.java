// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.mixin;

import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import org.jspecify.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads where structures change the density around them. */
@Mixin(Beardifier.class)
interface BeardifierAccessor {
	/** Everywhere outside it the density is untouched. Null when there are no structures. */
	@Accessor("affectedBox")
	@Nullable BoundingBox terramax$affectedBox();
}
