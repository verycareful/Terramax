package com.fury.terramax.core.fluvial;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.IntToDoubleFunction;

/** Gathers the rivers of a routed lattice into trees. */
final class RiverTrees {
	private final FlowLattice flow;
	private final StandingWater water;
	private final DrainageSettings settings;
	private final double[] beds;

	/** Where a river ends: at sea, in a lake that never fills, or on the floor of a dry pan. */
	private final boolean[] end;

	private final double[] riverFlow;

	/** The end each cell's water runs to. */
	private final int[] root;

	/** Rivers running into each cell, as a list through the cells: the first, and the next after each. */
	private final int[] firstUp;
	private final int[] nextUp;

	/** @param beds how low a river's bed lies in each cell */
	RiverTrees(
			final FlowLattice flow, final StandingWater water, final DrainageSettings settings,
			final double[] beds,
			final IntToDoubleFunction gain, final IntToDoubleFunction retention) {
		this.flow = flow;
		this.water = water;
		this.settings = settings;
		this.beds = beds;

		int size = flow.size();
		this.end = new boolean[size];

		for (int i = 0; i < size; i++) {
			end[i] = flow.surface(i) <= settings.baseLevelY() || flow.downstream(i) < 0
					|| water.isSink(i) || water.isTerminal(i) || water.isPlaya(i);
		}

		this.riverFlow = new double[size];
		flow.gather(i -> end[i] ? 0.0 : gain.applyAsDouble(i),
				i -> end[i] ? 0.0 : retention.applyAsDouble(i), riverFlow);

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
			if (isRiver(i)) {
				int next = flow.downstream(i);
				nextUp[i] = firstUp[next];
				firstUp[next] = i;
			}
		}
	}

	private boolean isRiver(final int i) {
		return riverFlow[i] >= settings.channelFlow();
	}

	/** The trees with a river in a square, whole. */
	List<RiverTree> near(final LatticeSquare square) {
		Map<Integer, Map<Long, Double>> lakes = new TreeMap<>();

		for (int c = 0; c < square.side() * square.side(); c++) {
			int i = square.inLattice(flow, c);

			if (isRiver(i)) {
				lakes.computeIfAbsent(root[i], r -> new HashMap<>());
			}
		}

		for (int i = 0; i < flow.size(); i++) {
			if (water.level(i) != DrainageSample.NO_LAKE && lakes.containsKey(root[i])) {
				lakes.get(root[i]).put(flow.worldCell(i), water.level(i));
			}
		}

		return lakes.entrySet().stream()
				.map(tree -> new RiverTree(stems(tree.getKey()), tree.getValue(), flow.spacing()))
				.toList();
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

	private boolean endsDry(final int mouth) {
		return flow.surface(mouth) > settings.baseLevelY()
				&& water.level(mouth) == DrainageSample.NO_LAKE;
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
			bed[k] = Math.max(beds[i], water.level(i));
			q[k] = riverFlow[i];
		}

		// Its last cell belongs to the sea, a lake or the larger river.
		q[count - 1] = q[count - 2];

		return new RiverStem(flow.worldCell(cells.getFirst()), x, z, bed, q,
				new RiverRoom(flow, root, cells).alongPath(x, z),
				into == null && endsDry(cells.getLast()), into);
	}
}
