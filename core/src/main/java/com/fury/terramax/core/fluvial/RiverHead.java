// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;

import java.util.function.Supplier;

/**
 * The place where a large river takes over from small streams.
 *
 * <p>The river is planned before the ground wears and the streams are found after it, so the two need
 * not agree. The river starts as wide as the widest stream or river that arrives, or as a spring of its
 * own, and grows to its planned width from there.
 */
final class RiverHead {
	/** Blocks over which it grows to its planned width. */
	static final double GROWING = 160.0;

	final double x;
	final double z;

	/** Half the planned width here. */
	final double half;

	/** Half the width of the widest large river that ends here, or 0. */
	private final double fed;

	/** Half the width it starts with, or NaN until somebody has asked. Always works out the same. */
	private volatile double start = Double.NaN;

	RiverHead(final double x, final double z, final double half, final double fed) {
		this.x = x;
		this.z = z;
		this.half = half;
		this.fed = fed;
	}

	boolean isKnown() {
		return !Double.isNaN(start);
	}

	/**
	 * Half the width it starts with.
	 *
	 * @param streams gives the pieces of small streams near this place, or null where there are none
	 */
	double start(final Supplier<Rivers.Piece[]> streams) {
		double known = start;

		if (Double.isNaN(known)) {
			known = widest(streams.get());
			start = known;
		}

		return known;
	}

	private double widest(final Rivers.Piece[] streams) {
		double widest = Math.max(StreamSquare.LEAST_HALF, fed);

		if (streams != null) {
			for (Rivers.Piece piece : streams) {
				double t = piece.along(x, z);
				double streamHalf = lerp(piece.half0(), piece.half1(), t);

				if (piece.distance(x, z, t) < half + streamHalf) {
					widest = Math.max(widest, streamHalf);
				}
			}
		}

		return widest;
	}
}
