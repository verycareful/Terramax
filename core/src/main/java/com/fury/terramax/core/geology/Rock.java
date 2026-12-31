// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.geology;

/** What the ground is made of, and how it stands up to weather and water. */
public enum Rock {
	LIMESTONE(3.4, 0.8),
	SANDSTONE(2.3, 1.0),
	SHALE(0.7, 1.5),
	GNEISS(2.4, 0.8),
	SCHIST(1.5, 1.1),
	GRANITE(3.2, 0.55),
	LAVA(2.4, 0.7),
	ASH(0.8, 1.4);

	private final double steepest;
	private final double erodibility;

	Rock(final double steepest, final double erodibility) {
		this.steepest = steepest;
		this.erodibility = erodibility;
	}

	/** Steepest slope a hillside of this rock holds, in blocks of height to a block. */
	public double steepest() {
		return steepest;
	}

	/** How fast streams cut it, as a share of the ordinary. */
	public double erodibility() {
		return erodibility;
	}
}
