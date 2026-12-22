package com.fury.terramax.core.erosion;

/** One solved square of ground. Safe to share between threads. */
public final class ErodedWindow {
	/** Height from which summits are eased, and the height they approach. */
	private static final double EASE_FROM = 1_400.0;
	private static final double EASE_RANGE = 450.0;

	private final KeptHeights heights;
	private final DrownedMouths mouths;

	ErodedWindow(final KeptHeights heights, final DrownedMouths mouths) {
		this.heights = heights;
		this.mouths = mouths;
	}

	/** Ground height. The position must lie in the usable square. */
	public double heightAt(final double x, final double z) {
		return mouths.lower(eased(heights.heightAt(x, z)), x, z);
	}

	/** Keeps the highest summits under the top of the world without cutting them flat. */
	private static double eased(final double height) {
		return height <= EASE_FROM ? height
				: EASE_FROM + EASE_RANGE * (1.0 - Math.exp(-(height - EASE_FROM) / EASE_RANGE));
	}
}
