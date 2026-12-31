// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.fluvial.Rivers.Piece;
import com.fury.terramax.core.util.SharedResults;
import com.fury.terramax.core.watch.LandWatch;
import java.util.Map;

/**
 * All rivers and streams as they lie in the finished ground.
 *
 * <p>Large rivers are planned before the ground wears, and shape it. Where they are steep, their water
 * is laid into the worn ground; small streams are only looked for there.
 */
public final class StreamMap {
	/** Stands for the level of water where there is none. */
	static final double NO_WATER = Double.NEGATIVE_INFINITY;

	private static final int SQUARES_KEPT = 256;

	private final long seed;
	private final DrainageMap drainage;
	private final WornGround ground;
	private final LandWatch watch;
	private final SharedResults<Map<Long, Piece[]>> squares = new SharedResults<>(SQUARES_KEPT);

	/** @param watch told while streams are looked for */
	public StreamMap(
			final long seed, final DrainageMap drainage, final WornGround ground, final LandWatch watch) {
		this.watch = watch;
		this.seed = seed;
		this.drainage = drainage;
		this.ground = ground;
	}

	/** Rivers and streams beside a column. The first to ask in a new square waits for all its ground. */
	public RiversBeside riversBeside(final double worldX, final double worldZ) {

		return drainage.riversBeside(worldX, worldZ).laidOn(
				ground, worldX, worldZ, streamsBeside(worldX, worldZ),
				head -> head.start(() -> streamsBeside(head.x, head.z)), drainage.ragged());
	}

	private Piece[] streamsBeside(final double worldX, final double worldZ) {
		long x = square(worldX);
		long z = square(worldZ);

		return squares.at(x, z, () -> solve(x, z))
				.get(Rivers.squareAt(worldX, worldZ));
	}

	private Map<Long, Piece[]> solve(final long x, final long z) {
		watch.layStreams();

		try {
			return StreamSquare.solve(seed, this, ground, x, z);
		} finally {
			watch.streamsLaid();
		}
	}

	/** Middle of the planned river whose water a place lies in, where that may turn out narrower, or null. */
	double[] middleOfGrowing(final double x, final double z) {
		return drainage.riversBeside(x, z).middleOfGrowing(x, z);
	}

	/** Whether {@link #riversBeside} answers at once here. */
	public boolean isReady(final double worldX, final double worldZ) {
		return squares.isDone(square(worldX), square(worldZ))
				&& drainage.riversBeside(worldX, worldZ).areLaid();
	}

	/** Blocks around a column within which its streams ask for ground. */
	public static double reach() {
		return StreamSquare.SIDE + StreamSquare.MARGIN + RiverHead.GROWING + Rivers.REACH;
	}

	/** West, north, east and south ends of the ground that the streams of a rectangle are looked for on. */
	public static double[] groundFor(final double west, final double north, final double east, final double south) {
		return new double[] {
				square(west) * StreamSquare.SIDE - StreamSquare.MARGIN,
				square(north) * StreamSquare.SIDE - StreamSquare.MARGIN,
				(square(east) + 1) * StreamSquare.SIDE + StreamSquare.MARGIN,
				(square(south) + 1) * StreamSquare.SIDE + StreamSquare.MARGIN};
	}

	/** Blocks between places that are asked about one by one, so that no water between them is missed. */
	public static double fineness() {
		return Rivers.SQUARE;
	}

	private static long square(final double at) {
		return (long) Math.floor(at / StreamSquare.SIDE);
	}

	/** Level of the large river as wide as planned, lake or sea over ground of this height, or {@link #NO_WATER}. */
	double waterAt(final double x, final double z, final double height) {
		RiverSample river = drainage.riversBeside(x, z).laidOn(ground, x, z, null, null, drainage.ragged()).at(x, z);
		double lake = drainage.lakeSurfaceAt(x, z);

		if (river.onWater()) {
			return river.level();
		}

		if (lake > height) {
			return lake;
		}

		return height < 0.0 && !drainage.isCutOff(x, z) ? 0.0 : NO_WATER;
	}

	/** Rain that runs off each node of a square grid, in the unit of a river's flow. */
	double[] runoff(final double west, final double north, final int size, final double cell) {
		return drainage.runoff(west, north, size, cell);
	}
}
