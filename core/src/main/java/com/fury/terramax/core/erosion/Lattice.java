package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

/** Values on a plain square grid, read back between its four nearest nodes. */
record Lattice(double originX, double originZ, double cell, int size, double[] values) {
	double at(final double x, final double z) {
		double a = (x - originX) / cell;
		double b = (z - originZ) / cell;
		int i = (int) a;
		int j = (int) b;
		int c = j * size + i;

		return lerp(lerp(values[c], values[c + 1], a - i),
				lerp(values[c + size], values[c + size + 1], a - i), b - j);
	}

	/** The value of the node closest to a point. */
	double nearest(final double x, final double z) {
		return values[(int) Math.round((z - originZ) / cell) * size
				+ (int) Math.round((x - originX) / cell)];
	}

	/** The part covering a square, so that the rest can be let go. */
	Lattice crop(final double centreX, final double centreZ, final double half) {
		int fromX = (int) ((centreX - half - originX) / cell);
		int fromZ = (int) ((centreZ - half - originZ) / cell);
		int kept = (int) Math.ceil(2.0 * half / cell) + 3;
		double[] part = new double[kept * kept];

		for (int j = 0; j < kept; j++) {
			System.arraycopy(values, (fromZ + j) * size + fromX, part, j * kept, kept);
		}

		return new Lattice(originX + fromX * cell, originZ + fromZ * cell, cell, kept, part);
	}
}
