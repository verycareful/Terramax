package com.fury.terramax.core.erosion;

/**
 * The cover of one column.
 *
 * @param cover    what lies on the rock
 * @param depth    thickness in blocks, 0 where the rock is bare
 * @param hardened blocks under it where its lowest part has turned to stone
 */
public record GroundCover(Cover cover, double depth, double hardened) {
	public static final GroundCover BARE = new GroundCover(Cover.NONE, 0.0, 0.0);

	static GroundCover of(final Cover cover, final double depth) {
		return new GroundCover(cover, depth, 0.0);
	}
}
