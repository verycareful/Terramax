// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.plate.CrustCell;
import com.fury.terramax.core.plate.Plate;
import com.fury.terramax.core.plate.PlateMap;
import com.fury.terramax.core.plate.PlateSample;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The high ground behind a continental collision, as a property of crust cells.
 *
 * <p><b>Why cells and not the margin.</b> Behind a range the ground belongs to the
 * other edges of the cell the walker has entered: a collision margin's own weight
 * falls to a fifth within 540 blocks behind the crest and to nothing by 1,200. A
 * plateau the size of Tibet cannot hang off one edge of a 6,000-block cell, so the
 * cells themselves carry it and the margin only says which cells those are.
 *
 * <p><b>Which cells.</b> The first ring is every continental cell that shares an
 * edge with a collision and sits on the plate riding over it. The second ring is
 * every continental cell of the same plate that shares an edge with a first-ring
 * cell. Both stand at full strength. A cell's strength is scaled by how much of an
 * edge the cells really share, and by how hard the collision converges through
 * {@link TerrainSettings.Plateau#strengthAt}, so that only a hard collision raises
 * a plateau at all.
 *
 * <p>The strength is a pure function of the cell's identity, so it is cached
 * without bound, like the drainage networks. A cell needs its neighbours'
 * neighbours classified, and recomputing that for every column would multiply the
 * cost of the whole plate pass.
 */
public final class CollisionPlateau implements PlateMap.CellField {
	/**
	 * Packs two cell coordinates into one key. Unique while both coordinates stay
	 * within 2^31 cells of the origin; at 6,000-block cells the 30-million-block
	 * world border is 5,000 cells out.
	 */
	private static final long KEY_STRIDE = 1L << 32;

	private final PlateMap plates;
	private final TerrainSettings.Plateau settings;

	private final Map<Long, Double> firstRing = new ConcurrentHashMap<>();
	private final Map<Long, Double> strength = new ConcurrentHashMap<>();

	public CollisionPlateau(final PlateMap plates, final TerrainSettings.Plateau settings) {
		this.plates = plates;
		this.settings = settings;
	}

	/** Plateau height carried by a whole cell, in blocks, before blending. */
	@Override
	public double valueAt(final long cellX, final long cellZ) {
		return settings.rise() * strengthOf(cellX, cellZ);
	}

	/** How strongly a cell stands behind a collision, in {@code [0, 1]}. */
	public double strengthOf(final long cellX, final long cellZ) {
		Long key = key(cellX, cellZ);
		Double cached = strength.get(key);

		if (cached != null) {
			return cached;
		}

		// Deliberate get-then-put rather than computeIfAbsent: this recurses into the
		// first-ring cache, and a racing duplicate computes the same pure value.
		double value = computeStrength(cellX, cellZ);
		strength.put(key, value);

		return value;
	}

	private double computeStrength(final long cellX, final long cellZ) {
		CrustCell own = plates.crustCellAt(cellX, cellZ);

		if (!own.isContinental()) {
			return 0.0;
		}

		Plate ownPlate = plates.plateOf(cellX, cellZ);
		double[] best = {firstRingOf(cellX, cellZ)};

		plates.forEachNeighbour(cellX, cellZ, (otherX, otherZ, adjacency) -> {
			if (adjacency <= best[0] || !samePlate(ownPlate, plates.plateOf(otherX, otherZ))) {
				return;
			}

			best[0] = Math.max(best[0], adjacency * firstRingOf(otherX, otherZ));
		});

		return best[0];
	}

	private double firstRingOf(final long cellX, final long cellZ) {
		Long key = key(cellX, cellZ);
		Double cached = firstRing.get(key);

		if (cached != null) {
			return cached;
		}

		double value = computeFirstRing(cellX, cellZ);
		firstRing.put(key, value);

		return value;
	}

	private double computeFirstRing(final long cellX, final long cellZ) {
		if (!plates.crustCellAt(cellX, cellZ).isContinental()) {
			return 0.0;
		}

		double[] best = {0.0};

		plates.forEachNeighbour(cellX, cellZ, (otherX, otherZ, adjacency) -> {
			if (adjacency <= best[0]) {
				return;
			}

			PlateSample margin = plates.marginBetween(cellX, cellZ, otherX, otherZ);

			if (RangeType.of(margin) != RangeType.CONTINENTAL_COLLISION
					|| !ridesOver(margin, cellX, cellZ)) {
				return;
			}

			best[0] = Math.max(best[0],
					adjacency * settings.strengthAt(Math.abs(margin.convergence())));
		});

		return best[0];
	}

	/**
	 * True where the given cell is on the plate riding over the collision.
	 *
	 * <p>{@link PlateSample#underthrustSign()} turns the across-axis, which runs
	 * positive toward the high cell, into one running positive into the plate riding
	 * over. So the high cell rides over when the sign is positive.
	 */
	private static boolean ridesOver(final PlateSample margin, final long cellX, final long cellZ) {
		boolean isHigh = margin.highCrust().cellX() == cellX && margin.highCrust().cellZ() == cellZ;

		return isHigh == (margin.underthrustSign() > 0);
	}

	private static boolean samePlate(final Plate a, final Plate b) {
		return a.cellX() == b.cellX() && a.cellZ() == b.cellZ();
	}

	private static Long key(final long cellX, final long cellZ) {
		return cellX * KEY_STRIDE + cellZ;
	}
}
