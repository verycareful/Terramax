// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.biome;

import com.fury.terramax.core.climate.RainBand;
import com.fury.terramax.core.climate.TemperatureBand;

/**
 * The biome of one column, and what it follows from.
 *
 * <p>The bands are those the biome was chosen by. Beside an edge they can differ from the bands
 * of the climate itself, as edges are moved to look natural.
 *
 * @param biome name of the biome, without a namespace
 */
public record BiomeSpot(String biome, Place place, TemperatureBand temperature, RainBand rain) {
}
