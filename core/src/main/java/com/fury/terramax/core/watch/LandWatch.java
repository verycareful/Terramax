// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.watch;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Tells whoever wants to show it which land of a world is being made, and how far it is.
 *
 * <p>The makers of the land report here while they work. They never read anything back, so land
 * comes out the same whether it is watched or not. While nobody watches, nothing is noted.
 */
public final class LandWatch {
	/** Measured with 24 threads. Only how they compare matters. */
	private static final double SECONDS_PER_AREA = 8.2;
	private static final double SECONDS_PER_LAND = 3.4;

	private final Map<Place, Making> wanted = new ConcurrentHashMap<>();
	private final Map<Region, Double> rivers = new ConcurrentHashMap<>();
	private final AtomicInteger streamsRunning = new AtomicInteger();

	/** How many are watching. Changed under this lock alone, so that notes are dropped with the last. */
	private volatile int watchers;
	private volatile boolean searching;
	private volatile int landsExpected;
	private volatile int riversExpected;
	private volatile Place lookedAt;

	/** A place in the world, in blocks. */
	public record Place(double x, double z) {
	}

	/** Numbers of a river area, counted in areas from the world's origin. */
	private record Region(long x, long z) {
	}

	/**
	 * What is being done.
	 *
	 * @param done share of all land needed that is made, by the time it takes
	 * @param unit what the pieces are
	 * @param part number of the piece worked on, from 1. 0 for {@link Unit#NONE}
	 * @param of   how many pieces are needed in all, as far as is known
	 */
	public record Now(LandStep step, double done, Unit unit, int part, int of) {
	}

	/** What a step goes through piece by piece. */
	public enum Unit {
		NONE,

		/** Wide areas in which rivers are traced. */
		REGION,

		/** Pieces of land, as {@link Making} tells of them. */
		LAND
	}

	/** Somebody starts to watch. Call {@link #close} once for each call. */
	public synchronized void open() {
		watchers++;
	}

	/** Somebody has stopped watching. The last to do so ends the notes and drops those there are. */
	public synchronized void close() {
		watchers--;

		if (watchers > 0) {
			return;
		}

		wanted.clear();
		rivers.clear();
		landsExpected = 0;
		riversExpected = 0;
		lookedAt = null;
	}

	/** Somebody waits for the piece of land around this centre. */
	public void want(final double centreX, final double centreZ) {
		if (watchers > 0) {
			wanted.computeIfAbsent(new Place(centreX, centreZ), Making::new);
		}
	}

	/** The notes on a piece of land, or empty if nobody watches or waits for it. */
	public Optional<Making> of(final double centreX, final double centreZ) {
		return Optional.ofNullable(wanted.get(new Place(centreX, centreZ)));
	}

	/** The piece of land around this centre could not be made. */
	public void giveUp(final double centreX, final double centreZ) {
		wanted.remove(new Place(centreX, centreZ));
	}

	/** Rivers will be traced in this many areas in all, and this many pieces of land will be needed. */
	public void expect(final int areas, final int lands) {
		riversExpected = areas;
		landsExpected = lands;
	}

	/** Rivers are being traced in an area, of which this share is done. */
	public void traceRivers(final long areaX, final long areaZ, final double done) {
		if (watchers > 0) {
			rivers.put(new Region(areaX, areaZ), done);
		}
	}

	/** Tracing them has ended, whatever came of it. */
	public void riversTraced(final long areaX, final long areaZ) {
		rivers.computeIfPresent(new Region(areaX, areaZ), (area, done) -> 1.0);
	}

	/** Whether a place to start is being looked for. */
	public void searching(final boolean now) {
		searching = now;
	}

	/** The search found a place that may do, and looks at it more closely. */
	public void lookAt(final double x, final double z) {
		lookedAt = new Place(x, z);
	}

	/** The place looked at last, empty while there is none. */
	public Optional<Place> lookedAt() {
		return Optional.ofNullable(lookedAt);
	}

	/** Streams are being laid somewhere. Call {@link #streamsLaid} whatever comes of it. */
	public void layStreams() {
		streamsRunning.incrementAndGet();
	}

	public void streamsLaid() {
		streamsRunning.decrementAndGet();
	}

	/** All pieces of land that somebody waited for since the watch was opened. */
	public Collection<Making> pieces() {
		return wanted.values();
	}

	/** What is being done now, or empty while no land is made. */
	public Optional<Now> now() {
		List<Making> left = wanted.values().stream().filter(land -> !land.isFinished()).toList();
		int traced = (int) rivers.values().stream().filter(done -> done >= 1.0).count();

		if (traced < rivers.size()) {
			return now(LandStep.RIVERS, Unit.REGION, traced + 1, Math.max(riversExpected, rivers.size()));
		}

		if (!left.isEmpty()) {
			LandStep behind = left.stream().filter(Making::isStarted).map(Making::step)
					.min(Comparator.naturalOrder()).orElse(LandStep.RIVERS);

			return now(behind, Unit.LAND, wanted.size() - left.size() + 1, lands());
		}

		if (streamsRunning.get() > 0) {
			return now(LandStep.STREAMS, Unit.NONE, 0, 0);
		}

		return searching ? now(LandStep.SEARCH, Unit.NONE, 0, 0) : Optional.empty();
	}

	private Optional<Now> now(final LandStep step, final Unit unit, final int part, final int of) {
		return Optional.of(new Now(step, done(), unit, part, of));
	}

	private int lands() {
		return Math.max(landsExpected, wanted.size());
	}

	/** Share of the land that is made, going by how long an area of rivers and a piece of land take. */
	private double done() {
		double areas = Math.max(riversExpected, rivers.size());
		double all = areas * SECONDS_PER_AREA + lands() * SECONDS_PER_LAND;
		double spent = SECONDS_PER_AREA * rivers.values().stream().mapToDouble(Double::doubleValue).sum()
				+ SECONDS_PER_LAND * wanted.values().stream().mapToDouble(Making::share).sum();

		return all == 0.0 ? 0.0 : Math.min(1.0, spent / all);
	}
}
