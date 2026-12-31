// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.climate;

import com.fury.terramax.core.util.Hashing;

/**
 * Where a world's equators and poles lie.
 *
 * <p>The seed places the equator, so worlds start in different climates. Every distance from it
 * within one cycle is equally likely, which gives each climate the chance of lying at the origin
 * that it has of covering any other land.
 *
 * <p>Latitude is a triangle wave along Z. The world is infinite: walking north forever should
 * bring you back through the tropics rather than into an endless ice sheet, and a triangle wave
 * does that with no seam, because it is continuous where it turns around.
 *
 * <p>Temperature and wind read the same instance. If they disagreed about the equator, trade winds
 * would blow over the wrong ground.
 */
public final class Latitude {
	private static final long SALT_EQUATOR = 0x3AF5D91C7B2E6847L;

	/** Equator to pole and back to the next equator, in distances from equator to pole. */
	private static final double CYCLE = 2.0;

	private final double equatorZ;
	private final double poleDistance;

	/** @param poleDistance blocks from equator to pole */
	public Latitude(final long seed, final double poleDistance) {
		this.poleDistance = poleDistance;
		this.equatorZ = (Hashing.unitDouble(seed, 0L, 0L, SALT_EQUATOR) - 0.5) * CYCLE * poleDistance;
	}

	/** World Z of the equator nearest to the origin. */
	public double equatorZ() {
		return equatorZ;
	}

	/** Latitude at a world Z, as 0 at an equator rising to 1 at a pole. */
	public double at(final double worldZ) {
		double cycle = Math.abs(worldZ - equatorZ) / poleDistance % CYCLE;

		return cycle <= 1.0 ? cycle : CYCLE - cycle;
	}

	/**
	 * Direction of increasing latitude at a world Z, as +1 or -1 in world Z, and 0 on the equator
	 * nearest to the origin.
	 *
	 * <p>The pole is toward +Z in some bands and toward -Z in others. Meridional flow has to
	 * follow that or the trade winds would blow the wrong way in every other band.
	 */
	double poleDirection(final double worldZ) {
		double cycle = Math.abs(worldZ - equatorZ) / poleDistance % CYCLE;

		return Math.signum(worldZ - equatorZ) * (cycle <= 1.0 ? 1.0 : -1.0);
	}
}
