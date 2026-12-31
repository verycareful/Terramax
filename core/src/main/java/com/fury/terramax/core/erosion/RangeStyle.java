// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.terrain.RangeType;
import java.util.EnumMap;
import java.util.Map;

/**
 * How one landform wears.
 *
 * @param gain        uplift multiplier on high ground
 * @param streamPower how fast streams cut
 * @param grain       small-scale variation of the hillside slope
 * @param creep       how strongly soil rounds the ground
 * @param headWidth   width, in blocks, of the catchment below which streams hardly cut
 * @param wear        1 where rivers have shaped the whole range, near 0 where it still has
 *                    the shape it was raised with
 * @param support     height the crust carries, as a share of the uplift
 */
record RangeStyle(
		double gain, double streamPower, double grain, double creep, double headWidth,
		double wear, double support) {

	static final RangeStyle NONE = new RangeStyle(0, 0, 0, 0, 0, 0, 0);

	/** Ground no margin or plume has raised. */
	static final RangeStyle PLAIN = new RangeStyle(1.4, 5, 0.3, 1, 90, 1, 0.85);

	private static final Map<RangeType, RangeStyle> BY_TYPE = new EnumMap<>(Map.of(
			RangeType.CONTINENTAL_COLLISION,
			new RangeStyle(4.0, 5, 0.65, 0, 0, 1, 1.22),
			RangeType.SUBDUCTION_ARC,
			new RangeStyle(2.6, 7, 0.5, 0.1, 0, 1, 0.68),
			RangeType.ISLAND_ARC,
			new RangeStyle(3.0, 9, 0.35, 0.1, 0, 1, 0.73),
			RangeType.CONTINENTAL_RIFT,
			new RangeStyle(1.3, 5, 0.4, 0, 20, 0.3, 0.55),
			RangeType.FAULT_BLOCK,
			new RangeStyle(1.2, 4, 0.5, 0, 25, 0.1, 1.75),
			RangeType.HOTSPOT,
			new RangeStyle(1.2, 6, 0.3, 0.1, 20, 0.2, 1),
			RangeType.OCEANIC_RIDGE,
			new RangeStyle(1.2, 5, 0.7, 0, 20, 0.25, 1.7),
			RangeType.TRANSFORM,
			new RangeStyle(1.6, 5, 0.5, 0.4, 40, 1, 1),
			RangeType.FOSSIL_SUTURE,
			new RangeStyle(1.6, 4, 0.3, 0.8, 50, 1, 0.75)));

	/** The style of a landform, or null for a type that raises nothing to erode. */
	static RangeStyle of(final RangeType type) {
		return BY_TYPE.get(type);
	}

	/** This plus a share of another, for building a weighted mean from {@link #NONE}. */
	RangeStyle plus(final double share, final RangeStyle o) {
		return new RangeStyle(
				gain + share * o.gain, streamPower + share * o.streamPower,
				grain + share * o.grain, creep + share * o.creep,
				headWidth + share * o.headWidth, wear + share * o.wear,
				support + share * o.support);
	}

	static RangeStyle mix(final RangeStyle a, final RangeStyle b, final double t) {
		return new RangeStyle(
				lerp(a.gain, b.gain, t), lerp(a.streamPower, b.streamPower, t),
				lerp(a.grain, b.grain, t), lerp(a.creep, b.creep, t),
				lerp(a.headWidth, b.headWidth, t), lerp(a.wear, b.wear, t),
				lerp(a.support, b.support, t));
	}
}
