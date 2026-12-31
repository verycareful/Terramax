// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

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

	/** The size right at a spring, and how fast a brook grows from it to the smallest river. */
	private static final double SPRING_WIDTH = 2.5;
	private static final double SPRING_DEPTH = 1.0;
	private static final double BROOK_EXPONENT = 0.5;

	private RiverSize() {
	}

	private static double exponent(final double least, final double great) {
		return Math.log(great / least) / -Math.log(LEAST_FLOW);
	}

	static double width(final double flow) {
		return size(flow, SPRING_WIDTH, LEAST_WIDTH, WIDTH_EXPONENT);
	}

	/** Width of a stream found on the finished ground: one block at its spring, a large river's where one begins. */
	static double streamWidth(final double flow) {
		double share = (flow - StreamSquare.LEAST_FLOW) / (RiverReaches.LARGE_FLOW - StreamSquare.LEAST_FLOW);

		return share < 1.0
				? 1.0 + (width(RiverReaches.LARGE_FLOW) - 1.0) * Math.pow(Math.max(0.0, share), BROOK_EXPONENT)
				: width(flow);
	}

	/** Depth in the middle. */
	static double depth(final double flow) {
		return size(flow, SPRING_DEPTH, LEAST_DEPTH, DEPTH_EXPONENT);
	}

	private static double size(
			final double flow, final double spring, final double least, final double exponent) {
		double share = flow / LEAST_FLOW;

		return share < 1.0
				? spring + (least - spring) * Math.pow(Math.max(0.0, share), BROOK_EXPONENT)
				: least * Math.pow(share, exponent);
	}
}
