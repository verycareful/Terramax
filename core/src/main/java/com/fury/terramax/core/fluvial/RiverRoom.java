// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.util.List;

/**
 * How far a river may stray from its cells without meeting a river of another basin.
 *
 * <p>Two rivers cannot cross if neither strays half as far as the way between their lines
 * of cells. How water runs in another basin may not be known here, since that basin can reach past
 * the lattice, but which cells are not of this one is. So every line that could join two of
 * them counts.
 */
final class RiverRoom {
	/** Share of the way to another basin's cells, short of half, so that a gap remains. */
	private static final double SHARE = 0.45;

	/** Cells around the river that are looked at, and the distance that is certain to be seen. */
	private static final int REACH_CELLS = 4;
	private static final double SEEN_CELLS = 4.5;

	/** Half of the eight ways between neighbours. The others are the same lines seen from their far end. */
	private static final int[] LINK_X = {1, 0, 1, -1};
	private static final int[] LINK_Z = {0, 1, 1, 1};

	private final FlowLattice flow;
	private final int[] root;
	private final List<Integer> cells;

	/** @param root the end each cell's water runs to */
	RiverRoom(final FlowLattice flow, final int[] root, final List<Integer> cells) {
		this.flow = flow;
		this.root = root;
		this.cells = cells;
	}

	double[] alongPath(final double[] x, final double[] z) {
		int links = x.length - 1;
		double[] room = new double[links * RiverStem.ROOM_SAMPLES + 1];

		for (int s = 0; s < room.length; s++) {
			int k = Math.min(links - 1, s / RiverStem.ROOM_SAMPLES);
			double t = (double) (s - k * RiverStem.ROOM_SAMPLES) / RiverStem.ROOM_SAMPLES;
			room[s] = SHARE * toOthers(cells.get(t < 0.5 ? k : k + 1),
					x[k] + (x[k + 1] - x[k]) * t, z[k] + (z[k + 1] - z[k]) * t);
		}

		return room;
	}

	private double toOthers(final int cell, final double x, final double z) {
		double nearest = SEEN_CELLS * flow.spacing();
		int own = root[cells.getFirst()];

		for (int dz = -REACH_CELLS; dz <= REACH_CELLS; dz++) {
			for (int dx = -REACH_CELLS; dx <= REACH_CELLS; dx++) {
				int i = cellAt(flow.cellX(cell) + dx, flow.cellZ(cell) + dz);

				if (i < 0 || root[i] == own) {
					continue;
				}

				nearest = Math.min(nearest, Math.hypot(
						x - flow.worldX(flow.cellX(i)), z - flow.worldZ(flow.cellZ(i))));

				for (int k = 0; k < LINK_X.length; k++) {
					int j = cellAt(flow.cellX(i) + LINK_X[k], flow.cellZ(i) + LINK_Z[k]);

					if (j >= 0 && root[j] != own && !isCut(i, k, own)) {
						nearest = Math.min(nearest, distance(x, z, i, j));
					}
				}
			}
		}

		return nearest;
	}

	private int cellAt(final int x, final int z) {
		return x < 0 || z < 0 || x >= flow.width() || z >= flow.depth() ? -1 : flow.index(x, z);
	}

	/** Whether water of this basin runs across a slanted line between two cells, so that nothing runs along it. */
	private boolean isCut(final int i, final int link, final int own) {
		if (LINK_X[link] == 0 || LINK_Z[link] == 0) {
			return false;
		}

		int beside = flow.index(flow.cellX(i) + LINK_X[link], flow.cellZ(i));
		int below = flow.index(flow.cellX(i), flow.cellZ(i) + LINK_Z[link]);

		return root[beside] == own && root[below] == own
				&& (flow.downstream(beside) == below || flow.downstream(below) == beside);
	}

	private double distance(final double x, final double z, final int from, final int to) {
		double startX = flow.worldX(flow.cellX(from));
		double startZ = flow.worldZ(flow.cellZ(from));
		double alongX = flow.worldX(flow.cellX(to)) - startX;
		double alongZ = flow.worldZ(flow.cellZ(to)) - startZ;
		double t = Math.clamp(((x - startX) * alongX + (z - startZ) * alongZ)
				/ (alongX * alongX + alongZ * alongZ), 0.0, 1.0);

		return Math.hypot(x - startX - alongX * t, z - startZ - alongZ * t);
	}
}
