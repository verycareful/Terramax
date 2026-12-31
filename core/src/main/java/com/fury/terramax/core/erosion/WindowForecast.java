// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out which windows travellers will need, soonest first.
 *
 * <p>Each traveller is taken to keep their course for a while. The ground around where they are
 * comes after everybody's path, since it only matters if they turn.
 */
final class WindowForecast {
	/** How long travellers are taken to keep their course. About twice what two windows take on few cores. */
	private static final double SECONDS_AHEAD = 30.0;

	/** Ground beyond the view that is prepared on every side, in blocks. */
	private static final double SURROUNDINGS = 1_024.0;

	/** Looks at a path this many times for each window it passes, so that no corner is missed. */
	private static final double LOOKS_PER_WINDOW = 8.0;

	private final double spacing;

	/** Lower is sooner: seconds for windows on a path, and more than any path has for the rest. */
	private final Map<Place, Double> urgency = new LinkedHashMap<>();

	/** Needed sooner than this, a window is worth more cores. Longer than two take on few. */
	private static final double SOON_SECONDS = 20.0;

	/** A window, by its number along each axis. */
	record Place(long indexX, long indexZ) {
	}

	/** @param soon whether somebody is about to need it */
	record Wanted(Place place, boolean soon) {
	}

	private WindowForecast(final double spacing) {
		this.spacing = spacing;
	}

	/** @param limit windows to name at most */
	static List<Wanted> of(
			final Iterable<Traveller> travellers, final double spacing, final int limit) {
		WindowForecast forecast = new WindowForecast(spacing);

		for (Traveller traveller : travellers) {
			forecast.addPath(traveller);
			forecast.addSurroundings(traveller);
		}

		return forecast.urgency.entrySet().stream()
				.sorted(Comparator.comparingDouble(Map.Entry::getValue))
				.limit(limit)
				.map(entry -> new Wanted(entry.getKey(), entry.getValue() < SOON_SECONDS)).toList();
	}

	private void addPath(final Traveller traveller) {
		int looks = (int) Math.ceil(
				traveller.speed() * SECONDS_AHEAD / spacing * LOOKS_PER_WINDOW);

		for (int look = 0; look <= looks; look++) {
			double seconds = looks == 0 ? 0.0 : SECONDS_AHEAD * look / looks;
			addSquare(traveller.x() + traveller.velocityX() * seconds,
					traveller.z() + traveller.velocityZ() * seconds,
					traveller.view(), place -> traveller.later() + seconds);
		}
	}

	private void addSurroundings(final Traveller traveller) {
		addSquare(traveller.x(), traveller.z(), traveller.view() + SURROUNDINGS,
				place -> traveller.later() + SECONDS_AHEAD + Math.hypot(
						place.indexX() - traveller.x() / spacing,
						place.indexZ() - traveller.z() / spacing));
	}

	@FunctionalInterface
	private interface Urgency {
		double of(Place place);
	}

	/** Every window that has a say in the ground of a square. */
	private void addSquare(
			final double x, final double z, final double half, final Urgency urgencyOf) {
		for (long j = before(z - half); j <= before(z + half) + 1; j++) {
			for (long i = before(x - half); i <= before(x + half) + 1; i++) {
				Place place = new Place(i, j);
				urgency.merge(place, urgencyOf.of(place), Math::min);
			}
		}
	}

	/** Number of the last window centre at or before a coordinate. */
	private long before(final double coordinate) {
		return (long) Math.floor(coordinate / spacing);
	}
}
