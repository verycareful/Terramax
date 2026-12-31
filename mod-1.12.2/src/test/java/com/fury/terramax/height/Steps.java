// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import net.minecraft.world.WorldType;

/** A world type of any height, for the checks alone. */
final class Steps extends WorldType implements TallWorldType {
	private final int height;

	Steps(int height) {
		super("steps");
		this.height = height;
	}

	@Override
	public int worldHeight(int dimension) {
		return dimension == 0 ? height : Heights.VANILLA;
	}
}
