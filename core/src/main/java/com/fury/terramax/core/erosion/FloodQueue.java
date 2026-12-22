package com.fury.terramax.core.erosion;

/** Lowest node first; equal heights by node number, so the order never depends on timing. */
final class FloodQueue {
	private final double[] heights;
	private final int[] nodes;
	private int size;

	FloodQueue(final int capacity) {
		heights = new double[capacity + 1];
		nodes = new int[capacity + 1];
	}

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
