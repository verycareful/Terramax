package com.fury.terramax.core.fluvial;

/** How wide and deep a river runs, from its flow. */
final class RiverSize {
	/** The smallest flow that is a river, and its size. */
	private static final double LEAST_FLOW = 0.0002;
	private static final double LEAST_WIDTH = 6.0;
	private static final double LEAST_DEPTH = 1.6;

	/** The size at a flow of 1, which only the largest rivers reach. */
	private static final double GREAT_WIDTH = 100.0;
	private static final double GREAT_DEPTH = 9.0;

	private static final double WIDTH_EXPONENT = exponent(LEAST_WIDTH, GREAT_WIDTH);
	private static final double DEPTH_EXPONENT = exponent(LEAST_DEPTH, GREAT_DEPTH);

	private RiverSize() {
	}

	private static double exponent(final double least, final double great) {
		return Math.log(great / least) / -Math.log(LEAST_FLOW);
	}

	static double width(final double flow) {
		return LEAST_WIDTH * Math.pow(Math.max(1.0, flow / LEAST_FLOW), WIDTH_EXPONENT);
	}

	/** Depth in the middle. */
	static double depth(final double flow) {
		return LEAST_DEPTH * Math.pow(Math.max(1.0, flow / LEAST_FLOW), DEPTH_EXPONENT);
	}
}
