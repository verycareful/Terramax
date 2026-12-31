// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/**
 * How open a place lies to waves and wind.
 *
 * @param waves  open water around the nearest sea, 0 in a closed bay to 1 far from any land
 * @param inland blocks to that sea, 0 in it
 * @param rise   height above the ground around, in units of how much that ground varies
 * @param lee    shelter from the wind behind higher ground, 0 to 1
 */
record Exposure(double waves, double inland, double rise, double lee) {
	/** Level ground far from the sea, for windows solved without knowing better. */
	static final Exposure UNKNOWN = new Exposure(0.0, ExposureGrid.FAR_INLAND, 0.0, 0.0);
}
