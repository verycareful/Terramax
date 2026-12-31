// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

/**
 * The result of a nearest-channel search, reused rather than allocated.
 *
 * <p>Two channels rather than one, because the second is what gives the divide.
 * Where the two nearest channels are equidistant, that locus is exactly the
 * drainage divide, since a divide is the Voronoi boundary of the channel network.
 * No divide structure is built anywhere in this subsystem; it falls out of here.
 *
 * <p>Mutable and caller-owned by design. This runs for every column of every chunk,
 * and allocating a result per column would be the dominant cost of the query.
 */
public final class NearestChannel {
	public double distance1;
	public double distance2;
	public double elevation1;
	public double discharge1;
	public int order1;
	public long stream1;
	public long stream2;

	/** No stream yet. As a packed cell it lies trillions of blocks out, so no stream has it. */
	private static final long NO_STREAM = Long.MIN_VALUE;

	/** Half the spacing channels are targeted at, used when only one stream is near. */
	private double fallbackHalfSpacing = 3_000.0;

	public void reset() {
		distance1 = Double.MAX_VALUE;
		distance2 = Double.MAX_VALUE;
		elevation1 = 0.0;
		discharge1 = 0.0;
		order1 = 0;
		stream1 = NO_STREAM;
		stream2 = NO_STREAM;
	}

	public void fallbackHalfSpacing(final double blocks) {
		this.fallbackHalfSpacing = blocks;
	}

	public double fallbackHalfSpacing() {
		return fallbackHalfSpacing;
	}

	/**
	 * Offers one candidate channel, keeping the nearest two <i>distinct streams</i>.
	 *
	 * <p>Only demotes the current best into second place when the newcomer belongs
	 * to a different stream. Otherwise second place would fill with the next segment
	 * of the same river, which says nothing about where a divide is.
	 */
	public void offer(
			final double distance, final long stream,
			final double elevation, final double flow, final int channelOrder) {
		if (distance < distance1) {
			if (stream != stream1) {
				distance2 = distance1;
				stream2 = stream1;
			}

			distance1 = distance;
			stream1 = stream;
			elevation1 = elevation;
			discharge1 = flow;
			order1 = channelOrder;
		} else if (stream != stream1 && distance < distance2) {
			distance2 = distance;
			stream2 = stream;
		}
	}

	public boolean found() {
		return distance1 < Double.MAX_VALUE;
	}

	/**
	 * Hillslope position: 0 on a channel, 1 on the divide.
	 *
	 * <p>Falls straight out of the two distances, with no divide ever having been
	 * located. Where the nearest two channels are equally far, the point is on the
	 * boundary between their catchments, which is what a divide is.
	 */
	public double hillslope() {
		if (!found()) {
			return 1.0;
		}

		// Only one stream in reach, which happens on a coastal strip or a small
		// island where there genuinely is no second river to be halfway between.
		// Fall back to the targeted spacing rather than declaring the whole area a
		// divide, which would leave it uncarved.
		if (distance2 == Double.MAX_VALUE) {
			return Math.min(1.0, distance1 / fallbackHalfSpacing);
		}

		double total = distance1 + distance2;

		return total <= 0.0 ? 0.0 : Math.min(1.0, 2.0 * distance1 / total);
	}
}
