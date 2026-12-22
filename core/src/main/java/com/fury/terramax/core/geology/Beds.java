package com.fury.terramax.core.geology;

import java.util.Arrays;
import java.util.random.RandomGenerator;

/** Rocks lying on one another, from the top down. The lowest goes on for ever. */
final class Beds {
	private static final double SEDIMENT_THICKNESS = 45.0;
	private static final double SEDIMENT_SPREAD = 0.85;

	/** What lies under shale, sandstone and limestone, as the chance of the first of two. */
	private static final double LIMESTONE_UNDER_SHALE = 0.55;
	private static final double SHALE_UNDER_SANDSTONE = 0.7;
	private static final double SHALE_UNDER_LIMESTONE = 0.65;

	private static final double LAVA_THICKNESS = 16.0;
	private static final double ASH_THICKNESS = 7.0;
	private static final double FLOW_SPREAD = 0.7;

	private final double[] floors;
	private final Rock[] rocks;

	private Beds(final double[] floors, final Rock[] rocks) {
		this.floors = floors;
		this.rocks = rocks;
	}

	/** Layers of a sea and its shores, which change as the water rises and falls. */
	static Beds sediments(final RandomGenerator random, final double thickness) {
		Builder beds = new Builder();
		Rock rock = Rock.LIMESTONE;

		while (beds.depth < thickness) {
			rock = under(rock, random.nextDouble());
			beds.add(rock, thickness(random, SEDIMENT_THICKNESS, SEDIMENT_SPREAD));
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

	/** Most beds are near the usual thickness, and a few are many times thicker. */
	private static double thickness(
			final RandomGenerator random, final double usual, final double spread) {
		return usual * Math.exp(spread * random.nextGaussian());
	}

	Rock at(final double depth) {
		int found = Arrays.binarySearch(floors, depth);

		return rocks[Math.min(rocks.length - 1, found < 0 ? -found - 1 : found)];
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
