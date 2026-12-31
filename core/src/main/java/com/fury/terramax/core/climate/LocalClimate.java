// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.climate;

/**
 * The climate that wears and covers the ground at one place.
 *
 * @param rain           rain falling here, measured as {@link Moisture#precipitation()} is
 * @param seaTemperature degrees C this place would have at the height of the sea
 */
public record LocalClimate(double rain, double seaTemperature) {
}
