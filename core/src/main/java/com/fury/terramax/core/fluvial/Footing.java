// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/** How a piece of river and the ground under it go together. */
enum Footing {
	/** The ground around it was worn with the river in it, and stands at least as high as its water. */
	HOLDS,

	/** The ground was worn down to the river at least, but may have worn further. */
	CUTS,

	/** Laid into finished ground, with its water under all that stands beside it. */
	SUNK
}
