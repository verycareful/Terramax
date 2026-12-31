// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.watch;

/** The steps in which land is made, in their order. */
public enum LandStep {
	/** Looking for a place to start. */
	SEARCH(0.0, 0.0),

	/** Finding where rain runs and rivers lie. */
	RIVERS(0.0, 0.35),

	/** Raising the land on a coarse grid while valleys cut into it. */
	VALLEYS(0.35, 0.44),

	/** Wearing it down on ever finer grids. */
	WEAR(0.44, 0.87),

	/** Letting loose rock slide and settle. */
	LOOSE_ROCK(0.87, 1.0),

	/** Running streams over the finished ground. */
	STREAMS(1.0, 1.0);

	private final double from;
	private final double until;

	LandStep(final double from, final double until) {
		this.from = from;
		this.until = until;
	}

	/** Share of the time for a piece of land that has passed when this step begins on it. */
	double from() {
		return from;
	}

	/** The same for when it ends. */
	double until() {
		return until;
	}
}
