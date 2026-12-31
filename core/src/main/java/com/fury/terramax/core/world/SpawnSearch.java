// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import com.fury.terramax.core.erosion.ErosionSettings;
import com.fury.terramax.core.terrain.MarginWeights;
import com.fury.terramax.core.terrain.RangeType;
import com.fury.terramax.core.terrain.TectonicHeight;
import com.fury.terramax.core.terrain.TerrainColumn;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Finds where a new player should start: dry land beside mountains, nearest the origin.
 *
 * <p>Most random points lie deep in a plate interior, with gentle ground to every
 * horizon, so an unbiased spawn hides what the world is for.
 */
public final class SpawnSearch {
	/** Margins that raise mountains on land. A fault block province is a rift spread wide. */
	private static final Set<RangeType> MOUNTAIN_BUILDING = EnumSet.of(
			RangeType.CONTINENTAL_COLLISION, RangeType.SUBDUCTION_ARC,
			RangeType.CONTINENTAL_RIFT, RangeType.FAULT_BLOCK);

	/** Blocks between candidates, along a ring and between rings. */
	private static final double STEP_BLOCKS = 256.0;

	/**
	 * How far to look before giving up.
	 *
	 * <p>Many times the crust spacing, so reaching it means the settings make no such
	 * land rather than that the search was unlucky.
	 */
	private static final double MAX_RADIUS_BLOCKS = 200_000.0;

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

	/** Blocks the ground must stand above the sea, so the spawn is not a beach at the waterline. */
	private static final double MIN_ABOVE_SEA = 2.0;

	/** Blocks around the start whose ground is needed before the game begins. */
	private static final double START_BLOCKS = 128.0;

	private SpawnSearch() {
	}

	/** @param distance blocks from the origin */
	public record Spawn(double worldX, double worldZ, double distance, TerrainColumn column) {
	}

	/** The nearest suitable column to the origin, or empty if none lies within the limit. */
	public static Optional<Spawn> find(final TerramaxWorld world) {
		world.watch().searching(true);

		try {
			return search(world);
		} finally {
			world.watch().searching(false);
		}
	}

	private static Optional<Spawn> search(final TerramaxWorld world) {
		int rings = (int) (MAX_RADIUS_BLOCKS / STEP_BLOCKS);

		for (int ring = 0; ring <= rings; ring++) {
			double radius = ring * STEP_BLOCKS;
			int points = Math.max(1, (int) Math.ceil(2.0 * Math.PI * radius / STEP_BLOCKS));

			for (int i = 0; i < points; i++) {
				double angle = 2.0 * Math.PI * i / points;
				double x = Math.rint(radius * Math.cos(angle));
				double z = Math.rint(radius * Math.sin(angle));

				if (!besideMountains(world.tectonic(), x, z)
						|| !highGroundInView(world.tectonic(), x, z)
						// Erosion raises no land where the uplift makes none.
						|| world.uplift().heightAt(x, z) <= world.tectonic().seaLevel()) {
					continue;
				}

				world.watch().lookAt(x, z);
				world.watch().expect(riverAreasAround(world, x, z), world.terrain().windowsAround(x, z, START_BLOCKS));

				// The rough ground settles most candidates. The finished ground, which is far
				// slower to solve, is asked only about a place that already looks right.
				if (!isDryLand(world, world.roughTerrain().columnAt(x, z))) {
					continue;
				}

				TerrainColumn column = world.terrain().columnAt(x, z);

				if (isDryLand(world, column)) {
					return Optional.of(new Spawn(x, z, Math.hypot(x, z), column));
				}
			}
		}

		return Optional.empty();
	}

	/** Asks the tectonic layer alone, which costs no river solve, before the full column. */
	private static boolean besideMountains(
			final TectonicHeight tectonic, final double x, final double z) {
		MarginWeights margins = new MarginWeights();
		tectonic.sample(x, z, margins);

		return mountainWeight(margins) >= MIN_MARGIN_WEIGHT;
	}

	private static boolean highGroundInView(
			final TectonicHeight tectonic, final double x, final double z) {
		double wanted = tectonic.seaLevel() + HIGH_GROUND_BLOCKS;

		for (int dz = -VIEW_BLOCKS; dz <= VIEW_BLOCKS; dz += VIEW_STEP_BLOCKS) {
			for (int dx = -VIEW_BLOCKS; dx <= VIEW_BLOCKS; dx += VIEW_STEP_BLOCKS) {
				if (tectonic.heightAt(x + dx, z + dz) >= wanted) {
					return true;
				}
			}
		}

		return false;
	}

	/** River areas that judging a candidate by its rough ground takes. */
	private static int riverAreasAround(final TerramaxWorld world, final double x, final double z) {
		ErosionSettings.Window rough = world.settings().erosion().rough();
		double spacing = rough.spacing();
		double reach = spacing + rough.fineMargin() + rough.wideMargin();
		double west = Math.floor(x / spacing) * spacing;
		double north = Math.floor(z / spacing) * spacing;

		return world.drainage().areasWithin(
				west - reach, north - reach, west + spacing + reach, north + spacing + reach);
	}

	private static boolean isDryLand(final TerramaxWorld world, final TerrainColumn column) {
		return column.isDry()
				&& column.surface() >= world.tectonic().seaLevel() + MIN_ABOVE_SEA;
	}

	/** Combined weight of every mountain-building margin. */
	public static double mountainWeight(final MarginWeights margins) {
		double total = 0.0;

		for (RangeType type : MOUNTAIN_BUILDING) {
			total += margins.of(type);
		}

		return total;
	}
}
