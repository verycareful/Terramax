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
 * @param fall      blocks its water falls per block, the nearest steps counting most
 * @param inside    how far the column lies to the inner side of a bend: 0 on a straight river or
 *                  in its middle, 1 at the inner bank of a tight one, negative toward the outer
 */
public record RiverSample(
		double edge, double distance, double level, double bed, double bank,
		double fall, double inside) {
	/** No limit to how low the ground may lie. */
	public static final double NO_BANK = Double.NEGATIVE_INFINITY;

	/** No river near. */
	public static final RiverSample NONE = new RiverSample(
			Double.MAX_VALUE, Double.MAX_VALUE, Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY, NO_BANK,
			0.0, 0.0);

	public boolean onWater() {
		return edge < 0.0;
	}
}
