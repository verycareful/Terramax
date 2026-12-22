package com.fury.terramax.core.geology;

/**
 * The rocks under one place, at every height.
 *
 * @param history      the beds this place shares with the rest of the world
 * @param top          height the top bed would reach had nothing worn away. Depths count
 *                     down from here
 * @param graniteDepth depth from which all is granite
 * @param core         the old rock under the beds, or {@link Rock#LAVA} where a volcano's
 *                     flows go all the way down
 */
public record RockColumn(RockHistory history, float top, float graniteDepth, Rock core) {

	/** @param height blocks above the sea, before {@code SummitEasing} */
	public Rock at(final double height) {
		return history.rockAt(top - height, graniteDepth, core);
	}
}
