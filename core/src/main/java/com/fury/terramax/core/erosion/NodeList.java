// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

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

	void set(final int index, final int node) {
		nodes[index] = node;
	}

	/** Makes room for this many nodes, to be put in with {@link #set}. */
	void resize(final int count) {
		if (count > nodes.length) {
			nodes = new int[Math.max(count, 2 * nodes.length)];
		}

		size = count;
	}

	int removeLast() {
		return nodes[--size];
	}

	void clear() {
		size = 0;
	}
}
