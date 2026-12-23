package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.climate.Moisture;
import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SharedTiles;

/** Ground and climate at the nodes rivers are worked out on, shared by all areas that need them. */
final class LandNodes {
	private static final int BLOCK_NODES = 64;

	/** Enough for four neighbouring areas and wide margins around them. */
	private static final int BLOCKS_KEPT = 400;

	private final SharedTiles<Block> blocks;

	/** @param dryness how much more water the air could hold */
	private record Block(double[] ground, double[] rain, double[] dryness) {
	}

	LandNodes(final HeightField uplift, final MoistureField moisture, final double spacing) {
		this.blocks = new SharedTiles<>(BLOCK_NODES, BLOCKS_KEPT, (firstX, firstZ, side) -> {
			Block block = new Block(
					new double[side * side], new double[side * side], new double[side * side]);

			for (int c = 0; c < side * side; c++) {
				double x = (firstX + c % side + 0.5) * spacing;
				double z = (firstZ + c / side + 0.5) * spacing;
				Moisture air = moisture.at(x, z);
				block.ground[c] = uplift.heightAt(x, z);
				block.rain[c] = Math.max(0.0, air.precipitation());
				block.dryness[c] = Math.max(0.0, air.saturation() * (1.0 - air.humidity()));
			}

			return block;
		});
	}

	/** Reads a square of nodes, row by row, into arrays of {@code side * side}. */
	void read(
			final long firstX, final long firstZ, final int side,
			final double[] ground, final double[] rain, final double[] dryness) {
		blocks.read(firstX, firstZ, side, (block, from, to) -> {
			ground[to] = block.ground[from];
			rain[to] = block.rain[from];
			dryness[to] = block.dryness[from];
		});
	}
}
