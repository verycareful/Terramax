// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/**
 * Soil and rubble lying on the rock.
 *
 * @param depth  thickness in blocks, 0 where the rock is bare. The top of it is the ground
 * @param rubble share that fell here lately and carries no plants yet, 0 to 1. The rest is soil
 */
public record LooseGround(double depth, double rubble) {
	public static final LooseGround NONE = new LooseGround(0.0, 0.0);
}
