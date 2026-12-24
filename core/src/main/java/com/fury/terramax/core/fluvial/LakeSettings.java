package com.fury.terramax.core.fluvial;

/**
 * Tuning for the lakes.
 *
 * <p><b>Water that leaves a lake wears its sill down,</b> and drains it once the sill is gone.
 * How far depends on three things. More water cuts deeper. Where ice shaped the land not long
 * ago there has been less time. And a large lake keeps its sediment, so that the water leaving
 * it has little to cut with: without that hardly a lake over 100 square kilometres would
 * be left, while on Earth such lakes hold more than half of all lake area.
 *
 * @param cellBlocks      node spacing, which sets the smallest lake and how true a shore is
 * @param squareCells     side in cells of the squares lakes are worked out for
 * @param marginCells     cells a square looks past its edge, which bounds the size of a lake
 * @param airCells        side in cells of the blocks that share one reading of the climate
 * @param sillWear        blocks a sill wears down under any lake
 * @param sillCut         blocks it wears down for the flow of the smallest river, more with the
 *                        square root of the flow
 * @param icyWear         share of that wear where ice was last to leave
 * @param icyCelsius      temperature at which ice was last to leave
 * @param iceFreeCelsius  temperature from which a sill wears in full
 * @param slowWearBlocks  area in square blocks at which a sill wears half as fast
 * @param leastDepth      depth in blocks below which there is no lake
 * @param squaresKept     squares held at once
 */
public record LakeSettings(
		double cellBlocks,
		int squareCells,
		int marginCells,
		int airCells,
		double sillWear,
		double sillCut,
		double icyWear,
		double icyCelsius,
		double iceFreeCelsius,
		double slowWearBlocks,
		double leastDepth,
		int squaresKept) {

	public LakeSettings {
		if (squareCells % airCells != 0 || marginCells % airCells != 0) {
			throw new IllegalArgumentException(
					"squares and margins must be whole numbers of climate blocks");
		}
	}

	double squareBlocks() {
		return squareCells * cellBlocks;
	}

	public static LakeSettings defaults() {
		return new LakeSettings(
				250.0,         // cellBlocks
				128,           // squareCells
				128,           // marginCells
				4,             // airCells
				120.0,         // sillWear
				60.0,          // sillCut
				0.5,           // icyWear
				-2.0,          // icyCelsius
				6.0,           // iceFreeCelsius
				30_000_000.0,  // slowWearBlocks
				3.0,           // leastDepth
				400);          // squaresKept
	}
}
