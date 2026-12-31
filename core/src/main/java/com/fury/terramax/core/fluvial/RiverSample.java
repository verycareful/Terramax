// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/**
 * What a column learns of the river it lies in or beside.
 *
 * @param edge      blocks to the nearest river's bank, negative on the water
 * @param distance  blocks to the middle of that river
 * @param level     its water level at this place
 * @param bed       height of the river's floor here, if this column is on the water
 * @param bank      lowest the ground beside it may lie without letting the water out, or
 *                  {@link #NO_BANK}
 * @param side      highest the ground beside water laid into it may stand, so that it slopes down to
 *                  it, or {@link #NO_SIDE}
 * @param fall      blocks its water falls per block, the nearest steps counting most
 * @param inside    how far the column lies to the inner side of a bend: 0 on a straight river or
 *                  in its middle, 1 at the inner bank of a tight one, negative toward the outer
 * @param foot      where a fall is near below, the water level at its foot, else {@link #NO_FALL}
 */
public record RiverSample(
		double edge, double distance, double level, double bed, double bank,
		double side, double fall, double inside, double foot) {
	/** No limit to how low the ground may lie. */
	public static final double NO_BANK = Double.NEGATIVE_INFINITY;

	/** No limit to how high the ground may stand. */
	public static final double NO_SIDE = Double.POSITIVE_INFINITY;

	/** No fall near. */
	public static final double NO_FALL = Double.NEGATIVE_INFINITY;

	/** How far the ground may lie under a river's bed before the water runs off down it. */
	private static final double OVERHANG = 1.5;

	/** No river near. */
	public static final RiverSample NONE = new RiverSample(
			Double.MAX_VALUE, Double.MAX_VALUE, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, NO_BANK,
			NO_SIDE, 0.0, 0.0, NO_FALL);

	/** The same with sides that reach up to a height at least. */
	RiverSample withSideOver(final double height) {
		return new RiverSample(edge, distance, level, bed, bank, Math.max(side, height), fall, inside, foot);
	}

	public boolean onWater() {
		return edge < 0.0;
	}

	/** Blocks from bank to bank. */
	public double width() {
		return 2.0 * (distance - edge);
	}

	/**
	 * The river's level over ground of this height. Beside a fall the river ends where the cliff
	 * does, and what lies lower belongs to the pool at its foot.
	 */
	public double levelOver(final double surface) {
		return foot != NO_FALL && surface < bed - OVERHANG ? foot : level;
	}
}
