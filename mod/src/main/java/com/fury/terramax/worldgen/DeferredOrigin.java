// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import java.util.function.Supplier;

import net.minecraft.world.level.ChunkPos;

/**
 * Lets a level's structure state look up its origin when a structure first asks for it.
 *
 * <p>The game builds that state every time a world loads. Finding a Terramax world's origin
 * takes seconds, and only structures placed at the origin need it.
 */
public interface DeferredOrigin {
	void terramax$deferOrigin(Supplier<ChunkPos> origin);
}
