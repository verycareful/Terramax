package com.fury.terramax.core.erosion;

import com.fury.terramax.core.terrain.HeightField;

/**
 * Everything a column's cover follows from. What is measured on the ground around it is worked
 * out only when asked for.
 *
 * @param depth  depth of the water over the ground, negative where it is dry
 * @param lake   whether that water is a lake rather than the sea
 * @param warmth temperature at the ground, in degrees C
 * @param patch  noise that moves the edges between covers
 * @param grain  the same for single blocks, within half of {@link #GRAIN} either way
 */
record Site(
		double x, double z, HeightField ground, double surface, double depth, boolean lake,
		Exposure exposure, double rain, double warmth, double patch, double grain) {
	/** Width of the band in which single blocks of two covers mix. */
	static final double GRAIN = 0.12;

	/** Blocks between the places a slope is measured over, and those a gully is. */
	private static final double SLOPE_REACH = 3.0;
	private static final double GULLY_REACH = 10.0;

	double slope() {
		return Math.hypot(ground.heightAt(x + SLOPE_REACH, z) - surface,
				ground.heightAt(x, z + SLOPE_REACH) - surface) / SLOPE_REACH;
	}

	/** Blocks by which the ground lies under the middle of the ground on all sides of it. */
	double hollow() {
		return (ground.heightAt(x + GULLY_REACH, z) + ground.heightAt(x - GULLY_REACH, z)
				+ ground.heightAt(x, z + GULLY_REACH) + ground.heightAt(x, z - GULLY_REACH)) / 4.0
				- surface;
	}
}
