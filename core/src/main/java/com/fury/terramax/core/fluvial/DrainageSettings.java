package com.fury.terramax.core.fluvial;

/**
 * Tuning for the drainage subsystem: how areas are solved, the carve and the query.
 *
 * <p><b>{@code baseLevelY} is -35, not sea level, and that is deliberate.</b> Rivers
 * grade to the low glacial stand as Earth's did, and the present sea then floods their
 * lower reaches. Three things fall out of it at once: rias, the continental shelf as
 * the drowned former coastal plain, and the possibility of fjords later without
 * revisiting a single channel elevation. Grading to y=0 instead would mean redoing
 * every channel in the world when the coast work lands.
 *
 * <p><b>{@code latticeBlocks} is 1,000 and cannot be much coarser.</b> Ranges are
 * about 5,000 blocks wide and regions sit 2,300 apart, so anything coarser cannot
 * resolve a gap through a ridge or the edge of a plateau. Water gaps are a named
 * target, and a lattice that cannot see a range cannot cut through one.
 *
 * <p><b>{@code closedBasinMinDepthBlocks} is what keeps endorheic basins rare.</b> A
 * 1,000-block lattice over noisy uplift finds hundreds of shallow depressions per
 * basin, and letting every one of them close the drainage above it put 78 percent of an
 * arid basin's land beyond reach of the sea, against about 18 percent on Earth. Most of
 * those pits are a few blocks deep, and a river crossing a sill that shallow cuts
 * through it rather than ponding behind it forever. Only a genuinely deep sill survives
 * incision, and those are the basins the design is after: Caspian, Tarim, Great Basin,
 * Lake Eyre.
 *
 * <p><b>{@code channelGradientScale} is what makes rivers cut.</b> Channel beds are not
 * read off the uplift surface. They are integrated upstream from each outlet by adding
 * the slope-area relation at every step, and the bed is then the lower of that profile
 * and the ground. Where uplift stands far above the profile, as in a mountain, the river
 * cuts a gorge; where the ground already sits near it, as on a plain, it barely cuts at
 * all. Valley depth becomes a consequence of relief and discharge rather than a
 * constant, which is the whole claim of making rivers primary.
 *
 * <p>The constant sets how fast the profile climbs inland, and it cuts both ways. Too
 * large and the profile meets the ground a short way upstream, so only coasts incise.
 * Too small and it stays near sea level far inland, giving canyons everywhere.
 *
 * @param latticeBlocks              node spacing
 * @param areaBlocks                 side of the square solved and kept at once
 * @param areaMarginBlocks           how far a solve reaches past its area, and how much further with each new try
 * @param areaMarginLimitBlocks      furthest a solve may reach, which bounds its memory. Areas that need more may disagree with their neighbours
 * @param baseLevelY                 elevation rivers grade to, the low glacial stand
 * @param channelSpacingTargetBlocks channel density aimed at
 * @param channelCatchmentCells      cells draining through one that make it a channel. A size rather than a flow, so
 *                                   that dry land has its valleys too
 * @param channelFlow                flow that makes a channel however small its catchment, and from which it is a river
 *                                   with water that holds the ground. Smaller streams start on the raw uplift, and
 *                                   holding them would leave peaks standing under their springs
 * @param slopeAreaExponent          exponent in the slope-area relation; makes headwaters steep
 * @param channelGradientScale       constant in the slope-area relation for channels; sets how deeply rivers incise
 * @param floodplainWidthFactor      how far a floodplain reaches toward the divide, per unit discharge
 * @param hillslopeExponent          skew on the channel-to-divide profile; 1.0 is pure smoothstep
 * @param detailFloorFraction        detail amplitude at a channel, as a share of its amplitude at a divide
 * @param evaporationFactor          share of the vapour deficit that dries the land before rain can run off it. Sets
 *                                   how much water rivers carry
 * @param lakeEvaporationFactor      share of the vapour deficit a lake loses from its surface. The deficit is an amount
 *                                   of vapour and rain a rate, and this makes the two comparable: at 1 hardly any land
 *                                   has more rain than loss, and hardly any hollow holds water
 * @param closedBasinMinDepthBlocks  sill depth below which a depression is incised through, not closed
 * @param bucketSizeBlocks           spatial index cell for the nearest-channel search
 * @param areaCacheLimit             solved areas held; sized for wide renders, not for play
 * @param lakes                      how lakes are found and how long they last
 */
public record DrainageSettings(
		double latticeBlocks,
		double areaBlocks,
		double areaMarginBlocks,
		double areaMarginLimitBlocks,
		double baseLevelY,
		double channelSpacingTargetBlocks,
		int channelCatchmentCells,
		double channelFlow,
		double slopeAreaExponent,
		double channelGradientScale,
		double floodplainWidthFactor,
		double hillslopeExponent,
		double detailFloorFraction,
		double evaporationFactor,
		double lakeEvaporationFactor,
		double closedBasinMinDepthBlocks,
		double bucketSizeBlocks,
		int areaCacheLimit,
		LakeSettings lakes) {

	public DrainageSettings {
		if (latticeBlocks <= 0.0) {
			throw new IllegalArgumentException("lattice spacing must be positive");
		}

		if (areaBlocks % latticeBlocks != 0.0 || areaMarginBlocks % latticeBlocks != 0.0) {
			throw new IllegalArgumentException(
					"areas and their margins must be whole numbers of cells, or neighbouring "
							+ "areas will sample different ground");
		}
	}

	public static DrainageSettings defaults() {
		return new DrainageSettings(
				1_000.0,      // latticeBlocks
				128_000.0,    // areaBlocks
				64_000.0,     // areaMarginBlocks
				1_024_000.0,  // areaMarginLimitBlocks
				-35.0,        // baseLevelY
				6_000.0,      // channelSpacingTargetBlocks
				8,            // channelCatchmentCells
				0.0002,       // channelFlow
				0.5,          // slopeAreaExponent
				0.0005,       // channelGradientScale
				0.35,         // floodplainWidthFactor
				1.0,          // hillslopeExponent
				0.15,         // detailFloorFraction
				1.0,          // evaporationFactor
				0.02,         // lakeEvaporationFactor
				75.0,         // closedBasinMinDepthBlocks
				2_000.0,      // bucketSizeBlocks
				256,          // areaCacheLimit
				LakeSettings.defaults());
	}
}
