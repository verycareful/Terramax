// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

/**
 * How much each kind of margin counts for at one column.
 *
 * <p>The provenance a biome needs and a height cannot give: a column can stand between a
 * rift and a collision, and both weights are here. Not normalised, so a quiet plate
 * interior reads as zero for every type rather than as wholly one of them. Two margins of
 * one type add up, so a weight can pass 1.
 */
public final class MarginWeights implements MarginListener {
	private static final int TYPES = RangeType.values().length;

	private final double[] weights = new double[TYPES];

	@Override
	public void accept(final RangeType type, final double weight) {
		weights[type.ordinal()] += weight;
	}

	public double of(final RangeType type) {
		return weights[type.ordinal()];
	}
}
