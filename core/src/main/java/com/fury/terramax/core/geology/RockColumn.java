// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.geology;

/**
 * The rocks under one place, at every height.
 *
 * @param history      the beds this place shares with the rest of the world
 * @param top          height the top bed would reach had nothing worn away. Depths count
 *                     down from here
 * @param coreDepth    depth from which the old rock lies under the beds
 * @param graniteDepth depth from which all is granite
 * @param core         the old rock under the beds, or {@link Rock#LAVA} where a volcano's
 *                     flows go all the way down
 */
public record RockColumn(RockHistory history, float top, float coreDepth, float graniteDepth,
		Rock core) {

	/** @param height blocks above the sea, before {@code SummitEasing} */
	public Rock at(final double height) {
		return history.rockAt(top - height, coreDepth, graniteDepth, core);
	}
}
