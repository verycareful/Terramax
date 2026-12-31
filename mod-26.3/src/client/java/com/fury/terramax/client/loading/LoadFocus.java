// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;

import org.jspecify.annotations.Nullable;

/** The chunk around which a level is being loaded. */
public record LoadFocus(ResourceKey<Level> dimension, ChunkPos chunk) {
	/** Mixed into the game's load tracker. */
	public interface Holder {
		/** Null until loading has a place. */
		@Nullable LoadFocus terramax$focus();
	}
}
