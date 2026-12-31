// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/**
 * The snow or ice of one column.
 *
 * @param kind  what it is
 * @param depth thickness in blocks, measured straight down. Under 1 it only dusts the ground
 */
public record Frost(Kind kind, double depth) {
	public static final Frost NONE = new Frost(Kind.NONE, 0.0);

	/** Ice on standing water, however thick. */
	static final Frost ON_WATER = new Frost(Kind.FROZEN_WATER, 1.0);

	/** Kinds of snow and ice. */
	public enum Kind {
		NONE,
		SNOW,
		/** Snow that drifted into a hollow and never settled. It does not carry any weight. */
		POWDER_SNOW,
		/** Snow that thawed and froze again in a gully too steep to hold it loose. */
		GULLY_ICE,
		FROZEN_WATER
	}
}
