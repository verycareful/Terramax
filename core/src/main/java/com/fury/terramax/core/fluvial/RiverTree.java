package com.fury.terramax.core.fluvial;

import java.util.List;
import java.util.Map;

/**
 * All rivers that end in one place, and the lakes they run through.
 *
 * <p>Everything about their shape follows from the tree alone, so that it comes out the same
 * in every area that holds the tree.
 *
 * @param stems   the rivers, each after the one it runs into
 * @param lakes   levels of the lakes in the tree's basin, by cell of the world
 * @param spacing blocks between cells
 */
record RiverTree(List<RiverStem> stems, Map<Long, Double> lakes, double spacing) {
	/**
	 * Level of the lake a point lies in, or {@link DrainageSample#NO_LAKE}. Reaches as far as
	 * {@link RiverArea#lakeSurfaceAt}. A lake lower than the sea is part of the sea.
	 */
	double lakeAt(final double x, final double z) {
		if (lakes.isEmpty()) {
			return DrainageSample.NO_LAKE;
		}

		long cellX = (long) Math.floor(x / spacing);
		long cellZ = (long) Math.floor(z / spacing);
		double level = DrainageSample.NO_LAKE;

		for (int k = 0; k < 4; k++) {
			level = Math.max(level, lakes.getOrDefault(
					FlowLattice.worldCell(cellX + k % 2, cellZ + k / 2), DrainageSample.NO_LAKE));
		}

		return level > 0.0 ? level : DrainageSample.NO_LAKE;
	}
}
