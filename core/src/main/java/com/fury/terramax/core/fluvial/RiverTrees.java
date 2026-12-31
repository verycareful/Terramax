// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntToDoubleFunction;

/** Gathers the rivers of a routed lattice into trees. */
final class RiverTrees {
	private final FlowLattice flow;
	private final StandingWater water;
	private final double[] beds;

	/** The cell where each cell's water ends up. */
	private final int[] mouths;

	/** Where a river ends: at sea, in a lake that never fills, or on the floor of a dry pan. */
	private final boolean[] end;

	private final double[] riverFlow;

	/** Cells a river runs through. One that dry air drinks from stays a river to its end. */
	private final boolean[] river;

	/** The end each cell's water runs to. */
	private final int[] root;

	/** Rivers running into each cell, as a list through the cells: the first, and the next after each. */
	private final int[] firstUp;
	private final int[] nextUp;

	/**
	 * @param beds   how low a river's bed lies in each cell
	 * @param mouths the cell where each cell's water ends up
	 */
	RiverTrees(
			final FlowLattice flow, final StandingWater water, final DrainageSettings settings,
			final double[] beds, final int[] mouths,
			final IntToDoubleFunction gain, final IntToDoubleFunction retention) {
		this.flow = flow;
		this.water = water;
		this.beds = beds;
		this.mouths = mouths;

		int size = flow.size();
		this.end = new boolean[size];

		for (int i = 0; i < size; i++) {
			end[i] = water.isEnd(i);
		}

		this.riverFlow = new double[size];
		flow.gather(i -> end[i] ? 0.0 : gain.applyAsDouble(i),
				i -> end[i] ? 0.0 : retention.applyAsDouble(i), riverFlow);

		this.river = new boolean[size];

		for (int rank = size - 1; rank >= 0; rank--) {
			int i = flow.processOrder()[rank];
			river[i] = !end[i] && (river[i] || riverFlow[i] >= settings.channelFlow());

			if (river[i]) {
				river[flow.downstream(i)] = true;
			}
		}

		// Pop order reaches a cell after the cell it drains into.
		this.root = new int[size];

		for (int i : flow.processOrder()) {
			root[i] = end[i] ? i : root[flow.downstream(i)];
		}

		this.firstUp = new int[size];
		this.nextUp = new int[size];
		Arrays.fill(firstUp, -1);

		// Backwards, so that each list runs in the order of the lattice.
		for (int i = size - 1; i >= 0; i--) {
			if (river[i]) {
				int next = flow.downstream(i);
				nextUp[i] = firstUp[next];
				firstUp[next] = i;
			}
		}
	}

	/** The trees with a river in a square, whole. */
	List<RiverTree> near(final LatticeSquare square) {
		Set<Integer> ends = new TreeSet<>();

		for (int c = 0; c < square.side() * square.side(); c++) {
			int i = square.inLattice(flow, c);

			if (river[i]) {
				ends.add(root[i]);
			}
		}

		return ends.stream().map(end -> new RiverTree(stems(end))).toList();
	}

	/** A river yet to be followed: the cell it ends in, the one before, and what it runs into. */
	private record Branch(int last, int before, RiverStem into) {
	}

	/** Follows the most water up from the end. What joins on the way are rivers of their own. */
	private List<RiverStem> stems(final int mouth) {
		List<RiverStem> stems = new ArrayList<>();
		Deque<Branch> open = new ArrayDeque<>();
		List<Integer> atMouth = upstream(mouth);
		RiverStem main = follow(new Branch(mouth, atMouth.getFirst(), null), stems, open);

		for (int other : atMouth.subList(1, atMouth.size())) {
			open.add(new Branch(mouth, other, main));
		}

		while (!open.isEmpty()) {
			follow(open.remove(), stems, open);
		}

		return stems;
	}

	private RiverStem follow(
			final Branch branch, final List<RiverStem> stems, final Deque<Branch> open) {
		List<Integer> cells = new ArrayList<>(List.of(branch.last, branch.before));
		List<int[]> joining = new ArrayList<>();
		List<Integer> up = upstream(branch.before);

		while (!up.isEmpty()) {
			for (int other : up.subList(1, up.size())) {
				joining.add(new int[] {cells.getLast(), other});
			}

			cells.add(up.getFirst());
			up = upstream(up.getFirst());
		}

		Collections.reverse(cells);
		RiverStem stem = stem(cells, branch.into);
		stems.add(stem);

		for (int[] other : joining) {
			open.add(new Branch(other[0], other[1], stem));
		}

		return stem;
	}

	/** The rivers that run into a cell, most water first. */
	private List<Integer> upstream(final int i) {
		List<Integer> found = new ArrayList<>();

		for (int up = firstUp[i]; up >= 0; up = nextUp[up]) {
			found.add(up);
		}

		found.sort(Comparator.comparingDouble(up -> -riverFlow[up]));

		return found;
	}

	private RiverStem stem(final List<Integer> cells, final RiverStem into) {
		int count = cells.size();
		double[] x = new double[count];
		double[] z = new double[count];
		double[] bed = new double[count];
		double[] q = new double[count];

		for (int k = 0; k < count; k++) {
			int i = cells.get(k);
			x[k] = flow.worldX(flow.cellX(i));
			z[k] = flow.worldZ(flow.cellZ(i));
			bed[k] = Math.max(Math.max(beds[i], water.flat(i)), water.level(i));
			q[k] = riverFlow[i];
		}

		int mouth = mouths[cells.getFirst()];

		// Its last cell belongs to the sea, a lake or the larger river.
		q[count - 1] = q[count - 2];

		return new RiverStem(flow.worldCell(cells.getFirst()), mouth, x, z, bed, q,
				new RiverRoom(flow, root, cells).alongPath(x, z),
				into == null && !water.isDrowned(cells.getLast()),
				water.isDrowned(mouth), water.restLevel(mouth), into);
	}
}
