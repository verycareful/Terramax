// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import java.util.Arrays;

/** Lowest node first; equal heights by node number, so the order never depends on timing. */
final class FloodQueue {
	private static final int FIRST_ROOM = 1_024;

	/** Slot 0 stays empty. */
	private double[] heights = new double[FIRST_ROOM];
	private int[] nodes = new int[FIRST_ROOM];
	private int size;

	boolean isEmpty() {
		return size == 0;
	}

	void clear() {
		size = 0;
	}

	private boolean isBefore(final double height, final int node, final int slot) {
		return height < heights[slot] || height == heights[slot] && node < nodes[slot];
	}

	private void place(final int slot, final double height, final int node) {
		heights[slot] = height;
		nodes[slot] = node;
	}

	void push(final double height, final int node) {
		int slot = ++size;

		if (size == nodes.length) {
			heights = Arrays.copyOf(heights, 2 * size);
			nodes = Arrays.copyOf(nodes, 2 * size);
		}

		while (slot > 1 && isBefore(height, node, slot / 2)) {
			place(slot, heights[slot / 2], nodes[slot / 2]);
			slot /= 2;
		}

		place(slot, height, node);
	}

	int pop() {
		int lowest = nodes[1];
		double height = heights[size];
		int node = nodes[size--];
		int slot = 1;

		while (2 * slot <= size) {
			int child = 2 * slot;

			if (child < size && isBefore(heights[child + 1], nodes[child + 1], child)) {
				child++;
			}

			if (isBefore(height, node, child)) {
				break;
			}

			place(slot, heights[child], nodes[child]);
			slot = child;
		}

		place(slot, height, node);

		return lowest;
	}
}
