// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import com.fury.terramax.core.util.Hashing;

/** The kind of land a player wants to start on. */
public enum StartLand {
	/** Dry land beside mountains, which shows what the world is for. */
	MOUNTAIN_FOOTHILLS,
	COAST,
	VOLCANIC_ISLANDS,
	RIFT_VALLEY,
	HIGH_PLATEAU,
	OPEN_PLAINS,
	OLD_WORN_HILLS,

	/** Any of the others, picked by the seed. */
	SURPRISE_ME;

	private static final long SALT_SURPRISE = 0x5C1E93A7D06B42F8L;

	/** The land to look for in a world: itself, or the one the seed picks for a surprise. */
	StartLand in(final long seed) {
		if (this != SURPRISE_ME) {
			return this;
		}

		StartLand[] all = values();

		return all[(int) (Hashing.unitDouble(seed, 0L, 0L, SALT_SURPRISE) * (all.length - 1))];
	}
}
