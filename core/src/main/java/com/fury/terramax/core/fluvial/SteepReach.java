// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.fluvial.Rivers.Piece;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.Waiting;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A stretch of a large river that only cuts the ground. Its course is planned, and its water is laid
 * into the ground once that is finished.
 */
final class SteepReach {
	private final RiverStem stem;

	/** Its first and last point on the whole river. */
	private final int from;
	private final int to;

	/** Where the whole river begins, or null, and how far from there this stretch starts. */
	private final RiverHead head;
	private final double past;

	/** Half the width of the widest large river that has joined before this stretch, or 0. */
	private final double fed;

	/** Level of what it runs into, unless that is a steep stretch too. */
	private final double rest;
	private SteepReach into;

	/** Its pieces by square, once somebody has asked for them. */
	private final AtomicReference<CompletableFuture<Map<Long, Piece[]>>> laid = new AtomicReference<>();

	/**
	 * @param whole the river it is part of
	 * @param from  its first point
	 * @param to    its last point, where the ground holds the river again or the river ends
	 * @param head  where the whole river begins as a large one, or null if in a lake
	 * @param past  blocks from there to the first point
	 * @param fed   half the width of the widest large river that has joined by then, or 0
	 */
	SteepReach(
			final RiverStem whole, final int from, final int to, final RiverHead head, final double past,
			final double fed) {
		this.fed = fed;
		this.head = head;
		this.past = past;
		this.from = from;
		this.to = to;
		this.rest = whole.level[to];
		this.stem = whole.startingAt(from);
		double top = whole.level[from];
		stem.endAt(to - from);
		stem.refine(SunkLevels.SPACING);
		stem.level = new double[stem.points()];
		Arrays.fill(stem.level, top);
	}

	/** Lets it end in a steep stretch of another river. */
	void endIn(final SteepReach other) {
		into = other;
	}

	/** Whether the piece that starts at a point of the whole river belongs to it. */
	boolean covers(final int point) {
		return point >= from && point < to;
	}

	/** Its pieces that may lie beside a place, or null. Waits for all the ground it runs over. */
	Piece[] near(final HeightField ground, final double x, final double z) {
		return on(ground).get(Rivers.squareAt(x, z));
	}

	/** Whether {@link #near} answers at once. */
	boolean isLaid() {
		CompletableFuture<Map<Long, Piece[]>> known = laid.get();

		return known != null && known.isDone();
	}

	private double[] levelsOn(final HeightField ground) {
		if (into == null) {
			return SunkLevels.of(stem, ground, stem.level[0], rest);
		}

		into.on(ground);

		return SunkLevels.into(stem, ground, stem.level[0], into.stem);
	}

	private Map<Long, Piece[]> on(final HeightField ground) {
		CompletableFuture<Map<Long, Piece[]>> known = laid.get();

		if (known != null) {
			return Waiting.on(known);
		}

		CompletableFuture<Map<Long, Piece[]>> mine = new CompletableFuture<>();

		if (!laid.compareAndSet(null, mine)) {
			return on(ground);
		}

		try {
			stem.level = levelsOn(ground);
			Footing[] footing = SunkLevels.footing(stem, into == null ? null : into.stem);
			double[] joined = new double[stem.points()];
			Arrays.fill(joined, fed);
			mine.complete(Rivers.sorted(List.of(Rivers.pieces(stem, footing, head, past, joined)), Rivers.Bounds.NONE));
		} catch (RuntimeException | Error failure) {
			// Later readers try again rather than wait for good.
			laid.set(null);
			mine.completeExceptionally(failure);

			throw failure;
		}

		return mine.join();
	}
}
