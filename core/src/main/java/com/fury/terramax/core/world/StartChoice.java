// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import java.util.List;
import java.util.stream.Stream;

/** Where a player wants to start. It moves the player and never changes any land. */
public record StartChoice(StartClimate climate, StartLand land) {
	public static final StartChoice DEFAULT =
			new StartChoice(StartClimate.ANY, StartLand.MOUNTAIN_FOOTHILLS);

	/**
	 * What to look for in a world, in order: the choice itself, its climate with the usual land, and
	 * the usual start.
	 */
	List<StartChoice> attempts(final long seed) {
		return Stream.of(
				new StartChoice(climate, land.in(seed)),
				new StartChoice(climate, DEFAULT.land),
				DEFAULT).distinct().toList();
	}
}
