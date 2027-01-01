// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import com.fury.terramax.core.terrain.Landform;
import com.fury.terramax.core.terrain.MarginWeights;
import com.fury.terramax.core.terrain.RangeType;
import com.fury.terramax.core.terrain.TectonicHeight;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.terrain.UpliftHeight;
import java.util.EnumSet;
import java.util.Set;

/**
 * Tells whether a place is the kind of land a player wants to start on.
 *
 * <p>Judged by the ground before erosion, which costs no river solve.
 */
final class StartGround {
	/** Margins that raise mountains on land. A fault block province is a rift spread wide. */
	private static final Set<RangeType> MOUNTAIN_BUILDING = EnumSet.of(
			RangeType.CONTINENTAL_COLLISION, RangeType.SUBDUCTION_ARC,
			RangeType.CONTINENTAL_RIFT, RangeType.FAULT_BLOCK);

	/** Smallest combined margin weight that counts as beside the mountains. */
	private static final double MIN_MARGIN_WEIGHT = 0.25;

	/**
	 * Height above the sea that some ground near the spawn must reach.
	 *
	 * <p>A margin whose plates barely close carries full weight and builds almost nothing,
	 * so its weight alone does not promise a mountain.
	 */
	private static final double HIGH_GROUND_BLOCKS = 400.0;

	/** How far from the spawn that high ground may lie, along each axis. */
	private static final int VIEW_BLOCKS = 3_000;

	/** Blocks between samples when looking for it. Ranges are thousands of blocks wide. */
	private static final int VIEW_STEP_BLOCKS = 300;

	/** Directions looked in from a place. Even, so that each has its opposite. */
	private static final int DIRECTIONS = 8;

	/** How far the sea may be from a start on the coast. */
	private static final double SHORE_BLOCKS = 160.0;

	/** How high above the sea such a start may be, so that it is not on top of a cliff. */
	private static final double SHORE_HEIGHT = 20.0;

	/**
	 * How far ocean crust may be from there. Without any, the water is a sunken basin inland rather
	 * than the sea.
	 */
	private static final double OCEAN_BLOCKS = 3_000.0;

	/** How far a water level may be from the sea's and still be the sea. */
	private static final double SEA_LEVEL_TOLERANCE = 0.5;

	/** Distances at which the sides of a rift are looked for. */
	private static final double RIFT_SIDE_STEP_BLOCKS = 500.0;
	private static final double RIFT_SIDE_BLOCKS = 3_000.0;

	/** How far both sides of a rift must stand above the start, so that it is the valley and not a shoulder. */
	private static final double RIFT_SIDE_HEIGHT = 100.0;

	/** Least height of a high plateau above the sea. */
	private static final double PLATEAU_HEIGHT = 300.0;

	/** How far around the start a plateau has to go on, and how much it may rise or fall there. */
	private static final double PLATEAU_BLOCKS = 600.0;
	private static final double PLATEAU_RELIEF = 80.0;

	/** The same for open plains. */
	private static final double PLAINS_BLOCKS = 1_200.0;
	private static final double PLAINS_RELIEF = 40.0;

	private final TerramaxWorld world;
	private final UpliftHeight uplift;
	private final double seaLevel;

	StartGround(final TerramaxWorld world) {
		this.world = world;
		this.uplift = world.uplift();
		this.seaLevel = world.tectonic().seaLevel();
	}

	/** Whether the ground before erosion is this kind of land, and above the sea. */
	boolean is(final StartLand land, final double x, final double z) {
		return switch (land) {
			case MOUNTAIN_FOOTHILLS -> besideMountains(x, z) && highGroundInView(x, z) && isAboveSea(x, z);
			case COAST -> isCoast(x, z);
			case VOLCANIC_ISLANDS -> isVolcanicIsland(x, z);
			case RIFT_VALLEY -> isRiftValley(x, z);
			case HIGH_PLATEAU -> isHighPlateau(x, z);
			case OPEN_PLAINS -> isOpenPlain(x, z);
			case OLD_WORN_HILLS -> isAboveSea(x, z) && landformAt(x, z) == Landform.OLD_WORN_RANGE;
			case SURPRISE_ME -> throw new IllegalArgumentException("The seed has to pick the land first");
		};
	}

	/** Whether eroded ground is low enough for this kind of land. Only a coast has a limit. */
	boolean isLowEnough(final StartLand land, final double surface) {
		return land != StartLand.COAST || surface <= seaLevel + SHORE_HEIGHT;
	}

	/** Whether roughly eroded ground still fits. Only the shore moves far enough to need asking. */
	boolean isStill(final StartLand land, final double x, final double z) {
		return land != StartLand.COAST || anyAround(x, z, SHORE_BLOCKS, (atX, atZ) -> {
			TerrainColumn column = world.roughTerrain().columnAt(atX, atZ);

			return !column.isDry() && Math.abs(column.waterLevel() - seaLevel) < SEA_LEVEL_TOLERANCE;
		});
	}

	private boolean isAboveSea(final double x, final double z) {
		return uplift.heightAt(x, z) > seaLevel;
	}

	private Landform landformAt(final double x, final double z) {
		return Landform.of(uplift.sample(x, z));
	}

	/** Asks the tectonic layer alone, which is cheaper than the full ground. */
	private boolean besideMountains(final double x, final double z) {
		MarginWeights margins = new MarginWeights();
		world.tectonic().sample(x, z, margins);

		return mountainWeight(margins) >= MIN_MARGIN_WEIGHT;
	}

	/** Combined weight of every mountain-building margin. */
	static double mountainWeight(final MarginWeights margins) {
		double total = 0.0;

		for (RangeType type : MOUNTAIN_BUILDING) {
			total += margins.of(type);
		}

		return total;
	}

	private boolean highGroundInView(final double x, final double z) {
		TectonicHeight tectonic = world.tectonic();
		double wanted = seaLevel + HIGH_GROUND_BLOCKS;

		for (int dz = -VIEW_BLOCKS; dz <= VIEW_BLOCKS; dz += VIEW_STEP_BLOCKS) {
			for (int dx = -VIEW_BLOCKS; dx <= VIEW_BLOCKS; dx += VIEW_STEP_BLOCKS) {
				if (tectonic.heightAt(x + dx, z + dz) >= wanted) {
					return true;
				}
			}
		}

		return false;
	}

	private boolean isCoast(final double x, final double z) {
		double height = uplift.heightAt(x, z);

		return height > seaLevel && isLowEnough(StartLand.COAST, height)
				&& anyAround(x, z, SHORE_BLOCKS, (atX, atZ) -> !isAboveSea(atX, atZ))
				&& anyAround(x, z, OCEAN_BLOCKS, this::isOcean);
	}

	private boolean isOcean(final double x, final double z) {
		UpliftHeight.Sample sample = uplift.sample(x, z);

		return sample.height() <= seaLevel && isOnOceanCrust(sample);
	}

	private static boolean isOnOceanCrust(final UpliftHeight.Sample sample) {
		return !sample.tectonic().plate().crust().isContinental();
	}

	private boolean isVolcanicIsland(final double x, final double z) {
		UpliftHeight.Sample sample = uplift.sample(x, z);

		if (sample.height() <= seaLevel) {
			return false;
		}

		return switch (Landform.of(sample)) {
			case VOLCANIC_ISLAND_CHAIN -> true;
			case SHIELD_VOLCANO -> isOnOceanCrust(sample);
			default -> false;
		};
	}

	private boolean isRiftValley(final double x, final double z) {
		UpliftHeight.Sample here = uplift.sample(x, z);

		if (here.height() <= seaLevel || Landform.of(here) != Landform.RIFT_VALLEY) {
			return false;
		}

		double side = here.height() + RIFT_SIDE_HEIGHT;

		for (int direction = 0; direction < DIRECTIONS / 2; direction++) {
			if (risesTo(side, x, z, direction) && risesTo(side, x, z, direction + DIRECTIONS / 2)) {
				return true;
			}
		}

		return false;
	}

	private boolean risesTo(final double height, final double x, final double z, final int direction) {
		double angle = angleOf(direction);

		for (double far = RIFT_SIDE_STEP_BLOCKS; far <= RIFT_SIDE_BLOCKS; far += RIFT_SIDE_STEP_BLOCKS) {
			if (uplift.heightAt(x + far * Math.cos(angle), z + far * Math.sin(angle)) >= height) {
				return true;
			}
		}

		return false;
	}

	private boolean isHighPlateau(final double x, final double z) {
		UpliftHeight.Sample here = uplift.sample(x, z);

		return here.height() >= seaLevel + PLATEAU_HEIGHT
				&& isPlateau(Landform.of(here))
				&& isLevelAround(x, z, here.height(), PLATEAU_BLOCKS, PLATEAU_RELIEF);
	}

	private static boolean isPlateau(final Landform landform) {
		return landform == Landform.PLATEAU || landform == Landform.PLATEAU_BEHIND_A_GREAT_RANGE;
	}

	private boolean isOpenPlain(final double x, final double z) {
		UpliftHeight.Sample here = uplift.sample(x, z);

		return here.height() > seaLevel
				&& Landform.of(here) == Landform.PLAIN
				&& isLevelAround(x, z, here.height(), PLAINS_BLOCKS, PLAINS_RELIEF);
	}

	/** Whether land around a place, up to this far, is dry and about as high. */
	private boolean isLevelAround(
			final double x, final double z, final double height, final double reach, final double relief) {
		Test uneven = (atX, atZ) -> {
			double there = uplift.heightAt(atX, atZ);

			return Math.abs(there - height) > relief || there <= seaLevel;
		};

		return !anyAround(x, z, reach / 2.0, uneven) && !anyAround(x, z, reach, uneven);
	}

	private interface Test {
		boolean at(double x, double z);
	}

	private static boolean anyAround(final double x, final double z, final double far, final Test test) {
		for (int direction = 0; direction < DIRECTIONS; direction++) {
			double angle = angleOf(direction);

			if (test.at(x + far * Math.cos(angle), z + far * Math.sin(angle))) {
				return true;
			}
		}

		return false;
	}

	private static double angleOf(final int direction) {
		return 2.0 * Math.PI * direction / DIRECTIONS;
	}
}
