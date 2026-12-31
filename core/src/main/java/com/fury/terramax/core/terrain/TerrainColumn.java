// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;

/**
 * Everything the terrain knows about one column.
 *
 * <p>The wide counterpart of {@link HeightField}: a height with the reasons for it, for
 * whoever has to decide what the ground is rather than only where it is.
 *
 * @param surface    finished ground height, equal to {@link TerrainHeight#heightAt}
 * @param waterLevel level of the water standing over the ground, or {@link #NO_WATER}
 * @param drainage   the nearest channel, and any lake
 * @param river      the river this column lies in or beside
 * @param uplift     what built the ground before rivers cut it: crust base, margin and
 *                   plume relief, plateau, and the region
 * @param margins    how much each kind of margin counts for here
 */
public record TerrainColumn(
		double surface, double waterLevel, DrainageSample drainage, RiverSample river,
		UpliftHeight.Sample uplift, MarginWeights margins) {

	/** Dry ground. Below every height, so comparing it with the surface reads as dry. */
	public static final double NO_WATER = Double.NEGATIVE_INFINITY;

	private static final double BLOCK_CENTRE = 0.5;

	public boolean isDry() {
		return waterLevel == NO_WATER;
	}

	/**
	 * Whether water fills a block here. Ground and water both fill the blocks whose middle they
	 * reach, so ground a little under the water's level still stands dry.
	 */
	public boolean isUnderWater() {
		return holdsWater(surface, waterLevel);
	}

	/** {@link #isUnderWater}, for a caller that has no column. */
	public static boolean holdsWater(final double surface, final double waterLevel) {
		return Math.ceil(waterLevel - BLOCK_CENTRE) > Math.ceil(surface - BLOCK_CENTRE);
	}

	/** The landform with the most say here, a plume included. */
	public RangeType rangeType() {
		return uplift.tectonic().type();
	}

	/** The part of the height raised as high ground behind a continental collision. */
	public double plateau() {
		return uplift.tectonic().plateau();
	}
}
