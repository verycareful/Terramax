// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/** Keeps the highest summits under the top of the world without cutting them flat. */
final class SummitEasing {
	/** Height from which summits are eased, and how far above it they can approach. */
	private static final double FROM = 1_400.0;
	private static final double RANGE = 450.0;

	/** Closest to the limit a height is undone, short of where the answer is endless. */
	private static final double MAX_SHARE = 0.999;

	private SummitEasing() {
	}

	static double ease(final double height) {
		return height <= FROM ? height
				: FROM + RANGE * (1.0 - Math.exp(-(height - FROM) / RANGE));
	}

	/** The height that {@link #ease} brings to this one. */
	static double undo(final double eased) {
		return eased <= FROM ? eased
				: FROM - RANGE * Math.log(1.0 - Math.min(MAX_SHARE, (eased - FROM) / RANGE));
	}
}
