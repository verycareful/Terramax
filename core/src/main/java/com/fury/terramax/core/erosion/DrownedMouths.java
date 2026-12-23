package com.fury.terramax.core.erosion;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Valleys the sea has flooded.
 *
 * <p>Rivers are graded to the low glacial stand, so near the coast a large one is cut below
 * the sea. The ground is solved down to the sea only, and the last stretch is lowered here:
 * the sea then fills that river's own valley and nothing beside it.
 *
 * @param away      distance to the nearest such river
 * @param bed       height of its bed
 * @param lakes     lakes nearby, whose rims stay whole
 * @param halfWidth half the width of the bed
 * @param reach     width of the slope from the bed up to the solved ground
 */
record DrownedMouths(Lattice away, Lattice bed, LakeGrid lakes, double halfWidth, double reach) {
	double lower(final double height, final double x, final double z) {
		double distance = away.at(x, z);

		if (distance >= reach + halfWidth) {
			return height;
		}

		double lowered = lerp(bed.at(x, z), height, smoothstep((distance - halfWidth) / reach));

		return Math.min(height, Math.max(lowered, lakes.lowestAt(x, z)));
	}

	void writeTo(final DataOutputStream out) throws IOException {
		away.writeTo(out);
		bed.writeTo(out);
		lakes.writeTo(out);
		out.writeDouble(halfWidth);
		out.writeDouble(reach);
	}

	static DrownedMouths readFrom(final DataInputStream in) throws IOException {
		return new DrownedMouths(Lattice.readFrom(in), Lattice.readFrom(in),
				LakeGrid.readFrom(in), in.readDouble(), in.readDouble());
	}
}
