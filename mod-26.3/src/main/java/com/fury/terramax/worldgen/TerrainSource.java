// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

/**
 * Where a density function or material rule finds the terrain of the world it is compiled for.
 *
 * <p>Mixed into {@code RandomState}, which owns the terrain, and into the contexts
 * that density functions and material rules are compiled in. None of them offers the world
 * seed otherwise.
 */
public interface TerrainSource {
	/** The terrain for this world's seed. The same instance every time for one version. */
	TerrainColumns terramax$columns(int generationVersion);

	/** Something made by a world that passes on the world's terrain. */
	interface Carrier {
		void terramax$carry(TerrainSource source);
	}
}
