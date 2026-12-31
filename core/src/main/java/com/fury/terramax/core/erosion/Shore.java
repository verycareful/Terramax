// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/** What kind of seashore a place on dry land belongs to. */
public enum Shore {
	/** Not beside the sea. */
	NONE,
	/** Sand or gravel that waves have thrown up. */
	BEACH,
	/** The same on a bay or river mouth that waves hardly reach. */
	SHELTERED_BEACH,
	/** Other low ground there, with nothing thrown up on it. */
	SHELTERED,
	/** Ground that rises steeply from the water. */
	ROCKY
}
