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

	public boolean isDry() {
		return waterLevel == NO_WATER;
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
