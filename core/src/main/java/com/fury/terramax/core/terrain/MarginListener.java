// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

/** Hears how much each margin counts for at one column, as the relief there is summed. */
@FunctionalInterface
public interface MarginListener {
	/** Hears nothing, for callers that want only the height. */
	MarginListener NONE = (type, weight) -> { };

	/**
	 * @param type   the landform the margin builds
	 * @param weight its say in the blend here, in {@code (0, 1]}: 1 on the margin itself,
	 *               falling to 0 at the edge of its reach and at triple junctions
	 */
	void accept(RangeType type, double weight);
}
