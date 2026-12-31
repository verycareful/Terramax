// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.plate;

/**
 * A tectonic plate: an identity and a motion vector.
 *
 * <p>Deliberately thin. Crust type and elevation are properties of the crust cells a plate
 * owns rather than of the plate itself. This is what a plate actually is at this scale:
 * something that moves as a unit, and therefore something that can converge with, diverge
 * from, or slide past its neighbours.
 *
 * @param cellX   nucleus lattice column identifying this plate
 * @param cellZ   nucleus lattice row identifying this plate
 * @param motionX x component of motion, magnitude in [0, 1]
 * @param motionZ z component of motion, magnitude in [0, 1]
 */
public record Plate(long cellX, long cellZ, double motionX, double motionZ) {
}
