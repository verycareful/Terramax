// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.biome;

import com.fury.terramax.core.terrain.Landform;

import java.util.Locale;

/** A kind of place that biomes are chosen for, each with rows of its own in {@link BiomeTable}. */
public enum Place {
	PLAIN,
	ROLLING,
	HILL,
	PLATEAU,
	MESA,
	/** A plain with rock domes. */
	INSELBERG,
	/** The high ground behind a great range. */
	CPLATEAU,
	RIFT,
	/** Basin and range. */
	BLOCKS,
	/** A great range. */
	COLLISION,
	FOOTHILLS,
	/** An old worn range. */
	SUTURE,
	/** Fault ridges. */
	TRANSFORM,
	/** A coastal volcanic range. */
	ARC,
	/** A volcanic island chain. */
	ISLANDARC,
	/** A shield volcano. */
	HOTSPOT,
	/** Islands on a mid-ocean ridge. */
	RIDGE,
	STEEP,
	/** Level ground under heavy rain. */
	WETLAND,
	RIVERBANK,
	LAKESHORE,
	BEACH,
	SHELTERED,
	ROCKY,
	FOGCOAST,
	RIVER,
	LAKE,
	SALTLAKE,
	SALTSHORE,
	/** The floor of a dried-up lake. */
	PLAYA,
	SHALLOW,
	DEEP,
	/** A small island far from any continent. */
	REMOTE;

	/** The place of open land with this landform. */
	static Place of(final Landform landform) {
		return switch (landform) {
			case PLAIN, SEA_FLOOR -> PLAIN;
			case ROLLING_HILLS -> ROLLING;
			case HILLS -> HILL;
			case PLATEAU -> PLATEAU;
			case MESA -> MESA;
			case PLAIN_WITH_ROCK_DOMES -> INSELBERG;
			case GREAT_RANGE -> COLLISION;
			case FOOTHILLS_OF_A_GREAT_RANGE -> FOOTHILLS;
			case PLATEAU_BEHIND_A_GREAT_RANGE -> CPLATEAU;
			case OLD_WORN_RANGE -> SUTURE;
			case COASTAL_VOLCANIC_RANGE -> ARC;
			case VOLCANIC_ISLAND_CHAIN -> ISLANDARC;
			case MID_OCEAN_RIDGE -> RIDGE;
			case RIFT_VALLEY -> RIFT;
			case BASIN_AND_RANGE -> BLOCKS;
			case FAULT_RIDGES -> TRANSFORM;
			case SHIELD_VOLCANO -> HOTSPOT;
		};
	}

	static Place named(final String name) {
		return valueOf(name.toUpperCase(Locale.ROOT));
	}
}
