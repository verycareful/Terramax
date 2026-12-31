// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

/** Implemented by a {@link net.minecraft.world.WorldType} whose worlds are taller than usual. */
public interface TallWorldType {
	/**
	 * How many blocks tall a dimension of such a world is. The server and every player work this out
	 * for themselves, so the answer may depend on nothing but the dimension.
	 *
	 * @return a multiple of 16 from {@link Heights#VANILLA} to {@link Heights#MAX}
	 */
	int worldHeight(int dimension);
}
