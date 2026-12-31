// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * All rivers that end in one place.
 *
 * <p>Everything about their shape follows from the tree and the lakes of the world alone, so
 * that it comes out the same in every area that holds the tree.
 *
 * @param stems the rivers, each after the one it runs into. Once shaped, those that begin anew at a
 *              lake on their way come last
 */
record RiverTree(List<RiverStem> stems) {
	/** Writes a tree that is not shaped yet. */
	void writeTo(final DataOutputStream out) throws IOException {
		Map<RiverStem, Integer> numbers = new IdentityHashMap<>();
		out.writeInt(stems.size());

		for (RiverStem stem : stems) {
			stem.writeTo(out, stem.into == null ? -1 : numbers.get(stem.into));
			numbers.put(stem, numbers.size());
		}
	}

	static RiverTree readFrom(final DataInputStream in) throws IOException {
		int count = in.readInt();
		// Shaping adds rivers to it.
		List<RiverStem> stems = new ArrayList<>();

		for (int i = 0; i < count; i++) {
			stems.add(RiverStem.readFrom(in, stems));
		}

		return new RiverTree(stems);
	}
}
