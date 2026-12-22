package com.fury.terramax.core.erosion;

import java.util.stream.IntStream;

/** Ground styles every 32 blocks, which is far finer than they change. */
final class StyleGrid {
	private static final double CELL = 32.0;

	/** Blocks past the solved square, so a node moved off its cell still has four nodes round it. */
	private static final double BORDER = 128.0;

	private final double originX;
	private final double originZ;
	private final int size;
	private final GroundStyle[] styles;

	StyleGrid(final StyleField field, final double centreX, final double centreZ, final double half) {
		this.size = (int) (2.0 * (half + BORDER) / CELL) + 1;
		this.originX = centreX - half - BORDER;
		this.originZ = centreZ - half - BORDER;
		this.styles = new GroundStyle[size * size];

		IntStream.range(0, styles.length).parallel().forEach(c ->
				styles[c] = field.at(originX + c % size * CELL, originZ + c / size * CELL));
	}

	GroundStyle at(final double x, final double z) {
		double a = (x - originX) / CELL;
		double b = (z - originZ) / CELL;
		int i = (int) a;
		int j = (int) b;
		int c = j * size + i;

		return GroundStyle.mix(
				GroundStyle.mix(styles[c], styles[c + 1], a - i),
				GroundStyle.mix(styles[c + size], styles[c + size + 1], a - i), b - j);
	}
}
