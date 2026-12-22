package com.fury.terramax.core.erosion;

import java.util.Arrays;

/** Node numbers in a row that grows as needed and keeps its room when cleared. */
final class NodeList {
	private static final int FIRST_ROOM = 256;

	private int[] nodes = new int[FIRST_ROOM];
	private int size;

	int size() {
		return size;
	}

	int get(final int index) {
		return nodes[index];
	}

	void add(final int node) {
		if (size == nodes.length) {
			nodes = Arrays.copyOf(nodes, 2 * size);
		}

		nodes[size++] = node;
	}

	void clear() {
		size = 0;
	}
}
