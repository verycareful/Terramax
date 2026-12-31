// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.geology;

import java.util.Arrays;
import java.util.random.RandomGenerator;

/** Rocks lying on one another, from the top down. The lowest goes on for ever. */
final class Beds {
	private static final double SEDIMENT_THICKNESS = 45.0;
	private static final double SEDIMENT_SPREAD = 0.85;

	/** Thick enough for a tall cliff of one rock, thin enough that digging down passes several. */
	private static final double THICKEST_SEDIMENT = 120.0;

	/** What lies under shale, sandstone and limestone, as the chance of the first of two. */
	private static final double LIMESTONE_UNDER_SHALE = 0.55;
	private static final double SHALE_UNDER_SANDSTONE = 0.7;
	private static final double SHALE_UNDER_LIMESTONE = 0.65;

	private static final double LAVA_THICKNESS = 16.0;
	private static final double ASH_THICKNESS = 7.0;
	private static final double FLOW_SPREAD = 0.7;

	/** Blocks of depth each entry of {@link #firstBed} stands for. */
	private static final double DEPTH_STEP = 4.0;

	private final double[] floors;
	private final Rock[] rocks;

	/** The bed at the top of each step of depth, from which a search goes down. */
	private final int[] firstBed;

	private Beds(final double[] floors, final Rock[] rocks) {
		this.floors = floors;
		this.rocks = rocks;
		this.firstBed = new int[(int) (floors[floors.length - 1] / DEPTH_STEP) + 1];

		for (int step = 1; step < firstBed.length; step++) {
			firstBed[step] = bedFrom(firstBed[step - 1], step * DEPTH_STEP);
		}
	}

	/** The bed at a depth, or the lowest one. No bed above {@code first} may reach so deep. */
	private int bedFrom(final int first, final double depth) {
		int bed = first;

		while (bed < floors.length - 1 && floors[bed] < depth) {
			bed++;
		}

		return bed;
	}

	/** Layers of a sea and its shores, which change as the water rises and falls. */
	static Beds sediments(final RandomGenerator random, final double thickness) {
		Builder beds = new Builder();
		Rock rock = Rock.LIMESTONE;

		while (beds.depth < thickness) {
			rock = under(rock, random.nextDouble());
			beds.add(rock, sedimentThickness(random));
		}

		return beds.build();
	}

	private static Rock under(final Rock rock, final double chance) {
		return switch (rock) {
			case SHALE -> chance < LIMESTONE_UNDER_SHALE ? Rock.LIMESTONE : Rock.SANDSTONE;
			case SANDSTONE -> chance < SHALE_UNDER_SANDSTONE ? Rock.SHALE : Rock.LIMESTONE;
			default -> chance < SHALE_UNDER_LIMESTONE ? Rock.SHALE : Rock.SANDSTONE;
		};
	}

	/** Lava flows with the ash of the eruptions between them. */
	static Beds flows(final RandomGenerator random, final double thickness) {
		Builder beds = new Builder();

		while (beds.depth < thickness) {
			beds.add(Rock.LAVA, thickness(random, LAVA_THICKNESS, FLOW_SPREAD));
			beds.add(Rock.ASH, thickness(random, ASH_THICKNESS, FLOW_SPREAD));
		}

		return beds.build();
	}

	/** Drawn again when too thick, so that the limit itself is not a common thickness. */
	private static double sedimentThickness(final RandomGenerator random) {
		double drawn;

		do {
			drawn = thickness(random, SEDIMENT_THICKNESS, SEDIMENT_SPREAD);
		} while (drawn > THICKEST_SEDIMENT);

		return drawn;
	}

	/** Most beds are near the usual thickness, and a few are many times thicker. */
	private static double thickness(
			final RandomGenerator random, final double usual, final double spread) {
		return usual * Math.exp(spread * random.nextGaussian());
	}

	Rock at(final double depth) {
		int step = Math.clamp((long) (depth / DEPTH_STEP), 0, firstBed.length - 1);

		return rocks[bedFrom(firstBed[step], depth)];
	}

	private static final class Builder {
		private double[] floors = new double[16];
		private Rock[] rocks = new Rock[16];
		private int count;
		private double depth;

		void add(final Rock rock, final double thickness) {
			if (count == rocks.length) {
				floors = Arrays.copyOf(floors, 2 * count);
				rocks = Arrays.copyOf(rocks, 2 * count);
			}

			depth += thickness;
			floors[count] = depth;
			rocks[count++] = rock;
		}

		Beds build() {
			return new Beds(Arrays.copyOf(floors, count), Arrays.copyOf(rocks, count));
		}
	}
}
