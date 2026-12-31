// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.region.RegionType;

/**
 * What a place would be called by somebody standing there.
 *
 * <p>A region only says what the ground is like where nothing raises it. A range built at a plate
 * edge, a volcano or the high ground behind a collision stands on top of the region and hides it.
 */
public enum Landform {
	PLAIN,
	ROLLING_HILLS,
	HILLS,
	PLATEAU,
	MESA,
	PLAIN_WITH_ROCK_DOMES,
	SEA_FLOOR,
	GREAT_RANGE,
	FOOTHILLS_OF_A_GREAT_RANGE,
	PLATEAU_BEHIND_A_GREAT_RANGE,
	OLD_WORN_RANGE,
	COASTAL_VOLCANIC_RANGE,
	VOLCANIC_ISLAND_CHAIN,
	MID_OCEAN_RIDGE,
	RIFT_VALLEY,
	BASIN_AND_RANGE,
	FAULT_RIDGES,
	SHIELD_VOLCANO;

	/**
	 * Blocks a range has to raise the ground before it counts for more than the region. The high
	 * ground behind a collision is no part of that.
	 */
	static final double RANGE_RELIEF = 40.0;

	/** The same for the high ground behind a collision, which rises slowly from the lowland. */
	private static final double HIGH_PLATEAU = 150.0;

	public static Landform of(final UpliftHeight.Sample uplift) {
		TectonicHeight.Sample tectonic = uplift.tectonic();
		RegionType region = uplift.region().region().type();

		if (tectonic.plateau() > HIGH_PLATEAU) {
			return PLATEAU_BEHIND_A_GREAT_RANGE;
		}

		if (tectonic.relief() - tectonic.plateau() <= RANGE_RELIEF) {
			return of(region);
		}

		return tectonic.type() == RangeType.CONTINENTAL_COLLISION && tectonic.foothills()
				? FOOTHILLS_OF_A_GREAT_RANGE : of(tectonic.type(), region);
	}

	/** True where plates pressed the ground together and folded its beds, which turns shale into slate. */
	public boolean isFolded() {
		return switch (this) {
			case GREAT_RANGE, FOOTHILLS_OF_A_GREAT_RANGE, OLD_WORN_RANGE -> true;
			default -> false;
		};
	}

	private static Landform of(final RangeType range, final RegionType region) {
		return switch (range) {
			case CONTINENTAL_COLLISION -> GREAT_RANGE;
			case FOSSIL_SUTURE -> OLD_WORN_RANGE;
			case SUBDUCTION_ARC -> COASTAL_VOLCANIC_RANGE;
			case ISLAND_ARC -> VOLCANIC_ISLAND_CHAIN;
			case OCEANIC_RIDGE -> MID_OCEAN_RIDGE;
			case CONTINENTAL_RIFT -> RIFT_VALLEY;
			case FAULT_BLOCK -> BASIN_AND_RANGE;
			case TRANSFORM -> FAULT_RIDGES;
			case HOTSPOT -> SHIELD_VOLCANO;
			case PASSIVE_MARGIN -> of(region);
		};
	}

	private static Landform of(final RegionType region) {
		return switch (region) {
			case PLAIN -> PLAIN;
			case ROLLING_HILLS -> ROLLING_HILLS;
			case HILL -> HILLS;
			case PLATEAU -> PLATEAU;
			case MESA -> MESA;
			case INSELBERG_PLAIN -> PLAIN_WITH_ROCK_DOMES;
			case OCEAN_FLOOR -> SEA_FLOOR;
		};
	}
}
