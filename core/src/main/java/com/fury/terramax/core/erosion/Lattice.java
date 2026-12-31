// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;

import com.fury.terramax.core.util.PackedValues;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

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

	/**
	 * The value on a smooth surface through the nodes, within the range of the four nearest. Read
	 * in straight lines, a slope would show the grid as facets.
	 */
	double smoothAt(final double x, final double z) {
		double a = (x - originX) / cell;
		double b = (z - originZ) / cell;
		int i = (int) a;
		int j = (int) b;
		double[] rows = new double[4];

		for (int k = 0; k < 4; k++) {
			int row = Math.clamp(j + k - 1, 0, size - 1) * size;
			rows[k] = curve(values[row + Math.max(0, i - 1)], values[row + i],
					values[row + i + 1], values[row + Math.min(size - 1, i + 2)], a - i);
		}

		int c = j * size + i;
		double lowest = Math.min(Math.min(values[c], values[c + 1]),
				Math.min(values[c + size], values[c + size + 1]));
		double highest = Math.max(Math.max(values[c], values[c + 1]),
				Math.max(values[c + size], values[c + size + 1]));

		return Math.clamp(curve(rows[0], rows[1], rows[2], rows[3], b - j), lowest, highest);
	}

	/** Catmull and Rom's curve from the second value to the third. */
	private static double curve(
			final double before, final double from, final double to, final double after,
			final double t) {
		return from + 0.5 * t * (to - before
				+ t * (2.0 * before - 5.0 * from + 4.0 * to - after
						+ t * (3.0 * (from - to) + after - before)));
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

	void writeTo(final DataOutputStream out) throws IOException {
		out.writeDouble(originX);
		out.writeDouble(originZ);
		out.writeDouble(cell);
		out.writeInt(size);
		PackedValues.writeDoubles(out, values, size);
	}

	static Lattice readFrom(final DataInputStream in) throws IOException {
		double originX = in.readDouble();
		double originZ = in.readDouble();
		double cell = in.readDouble();
		int size = in.readInt();

		return new Lattice(originX, originZ, cell, size, PackedValues.readDoubles(in, size));
	}
}
