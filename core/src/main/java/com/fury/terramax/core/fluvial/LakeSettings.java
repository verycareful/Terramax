// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/**
 * Tuning for the lakes.
 *
 * <p><b>Water that leaves a lake wears its sill down,</b> and drains it once the sill is gone.
 * How far depends on three things. More water cuts deeper, so a large river saws a canyon through
 * a ridge where a brook leaves a lake standing behind it. Where ice shaped the land not long
 * ago there has been less time. And a large lake keeps its sediment, so that the water leaving
 * it has little to cut with: without that hardly a lake over 100 square kilometres would
 * be left, while on Earth such lakes hold more than half of all lake area.
 *
 * <p>A hollow that no river runs through is mostly drained: water would stand in every dent of
 * rough ground otherwise.
 *
 * <p><b>A closed basin keeps all the sediment its rivers bring,</b> which levels its lowest part.
 * Where hardly any water stands on that floor, it lies dry.
 *
 * @param sillCut         blocks a sill wears down under the smallest river, more with the square
 *                        root of the flow. A sill wears below the
 *                        sea only toward a closed basin that lies lower
 * @param dryWear         blocks it wears down where less water than a river leaves
 * @param icyWear         share of that wear where ice was last to leave
 * @param icyCelsius      temperature at which ice was last to leave
 * @param iceFreeCelsius  temperature from which a sill wears in full
 * @param slowWearBlocks  area in square blocks at which a sill wears half as fast
 * @param leastDepth      depth in blocks below which there is no lake
 * @param levelledShare   share of a closed basin, from its lowest ground up, that sediment levels
 * @param deepestSediment most blocks of sediment on the floor of a closed basin
 */
public record LakeSettings(
		double sillCut,
		double dryWear,
		double icyWear,
		double icyCelsius,
		double iceFreeCelsius,
		double slowWearBlocks,
		double leastDepth,
		double levelledShare,
		double deepestSediment) {

	public static LakeSettings defaults() {
		return new LakeSettings(
				30.0,           // sillCut
				250.0,          // dryWear
				0.5,            // icyWear
				-2.0,           // icyCelsius
				6.0,            // iceFreeCelsius
				150_000_000.0,  // slowWearBlocks
				3.0,            // leastDepth
				0.15,           // levelledShare
				60.0);          // deepestSediment
	}
}
