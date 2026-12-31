// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Part of the ground that drains together, and the parts further up that drain into it.
 *
 * <p>Catchments differ in size by a thousand times, so a large one is cut into branches to be
 * worked on side by side. All nodes that drain straight to the same node are in one branch,
 * in a fixed order. Sums taken over them therefore never depend on how the work was shared out.
 */
final class Branch {
	/** Nodes after which a branch stops and leaves the rest to its children. */
	private static final int NODES = 4_096;

	/** Most children a branch leaves the rest to. */
	private static final int CHILDREN = 4;

	/** Each after the one it drains to, which for the first ones lies in the parent. */
	private final NodeList nodes = new NodeList();

	/** Nodes whose donors are still to be found, the next one last. */
	private final NodeList waiting = new NodeList();

	/** Kept from one climb to the next, as their lists are costly to grow again. */
	private final List<Branch> children = new ArrayList<>();
	private int childCount;

	/** Adds the nodes that drain straight to a node to a list, the first of them last. */
	@FunctionalInterface
	interface Donors {
		void addTo(NodeList list, int node);
	}

	/** Starts again with nothing. */
	void clear() {
		nodes.clear();
		waiting.clear();
		childCount = 0;
	}

	/** Adds what drains straight to a node which itself is not part of the branch. */
	void startAt(final int node, final Donors donors) {
		donors.addTo(waiting, node);
	}

	/**
	 * Climbs to everything upstream.
	 *
	 * <p>Goes up each stream to its end before the next. Nodes that follow each other in the
	 * list then mostly lie side by side in memory, which is what makes working through a large
	 * catchment fast.
	 */
	void climb(final Donors donors) {
		while (waiting.size() > 0 && nodes.size() < NODES) {
			int c = waiting.removeLast();
			nodes.add(c);
			donors.addTo(waiting, c);
		}

		if (waiting.size() > 0) {
			leaveToChildren(donors);
			forEachChild(child -> child.climb(donors));
		}
	}

	/** Takes the nodes still waiting, and starts a few children at them. */
	private void leaveToChildren(final Donors donors) {
		int left = waiting.size();
		childCount = Math.min(CHILDREN, left);

		while (children.size() < childCount) {
			children.add(new Branch());
		}

		for (int k = 0; k < childCount; k++) {
			children.get(k).clear();
		}

		for (int q = 0; q < left; q++) {
			int c = waiting.removeLast();
			nodes.add(c);
			children.get((int) ((long) q * childCount / left)).startAt(c, donors);
		}
	}

	private void forEachChild(final Consumer<Branch> work) {
		if (childCount > 0) {
			children.subList(0, childCount).parallelStream().forEach(work);
		}
	}

	/** Works on every branch after the one it drains into. */
	void upstream(final Consumer<NodeList> work) {
		work.accept(nodes);
		forEachChild(child -> child.upstream(work));
	}

	/** Works on every branch before the one it drains into. */
	void downstream(final Consumer<NodeList> work) {
		forEachChild(child -> child.downstream(work));
		work.accept(nodes);
	}
}
