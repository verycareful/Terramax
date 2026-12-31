// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

/**
 * The cover of one column.
 *
 * @param cover    what lies on the rock
 * @param depth    thickness in blocks, 0 where the rock is bare
 * @param hardened blocks under it where its lowest part has turned to stone
 * @param frost    snow or ice. It takes the place of the topmost cover and rock, except that
 *                 frozen water lies on the water
 */
public record GroundCover(Cover cover, double depth, double hardened, Frost frost) {
	public static final GroundCover BARE = of(Cover.NONE, 0.0);

	static GroundCover of(final Cover cover, final double depth) {
		return new GroundCover(cover, depth, 0.0, Frost.NONE);
	}

	GroundCover under(final Frost lying) {
		return lying == Frost.NONE ? this : new GroundCover(cover, depth, hardened, lying);
	}
}
