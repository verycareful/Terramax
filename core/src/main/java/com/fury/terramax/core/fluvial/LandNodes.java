package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.climate.Moisture;
import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SharedTiles;

/** Ground and climate at the nodes rivers are worked out on, shared by all areas that need them. */
final class LandNodes {
	private static final int TILE_NODES = 64;

	/** Enough for an area with a wide margin and its neighbours. */
	private static final int TILES_KEPT = 2_500;

	private final SharedTiles<Tile> tiles;
	private final int airCells;

	private record Tile(double[] ground, Air air) {
	}

	/** @param airCells nodes along the side of the blocks that share one reading of the climate */
	LandNodes(
			final HeightField uplift, final MoistureField moisture,
			final TemperatureField temperature, final double spacing, final int airCells) {
		this.airCells = airCells;
		this.tiles = new SharedTiles<>(TILE_NODES, TILES_KEPT, (firstX, firstZ, side) -> {
			Tile tile = new Tile(new double[side * side], new Air(side / airCells, side / airCells, airCells));

			for (int c = 0; c < side * side; c++) {
				tile.ground[c] = uplift.heightAt(
						(firstX + c % side + 0.5) * spacing, (firstZ + c / side + 0.5) * spacing);
			}

			Air air = tile.air;

			for (int block = 0; block < air.rain().length; block++) {
				int cellX = block % air.across() * airCells + airCells / 2;
				int cellZ = block / air.across() * airCells + airCells / 2;
				double x = (firstX + cellX) * spacing;
				double z = (firstZ + cellZ) * spacing;
				Moisture here = moisture.at(x, z);
				air.rain()[block] = Math.max(0.0, here.precipitation());
				air.dryness()[block] = Math.max(0.0, here.saturation() * (1.0 - here.humidity()));
				air.celsius()[block] = temperature.at(x, z,
						Math.max(0.0, tile.ground[cellZ * side + cellX]));
			}

			return tile;
		});
	}

	/**
	 * Reads a rectangle of nodes that begins and ends at whole blocks of climate.
	 *
	 * @param ground takes the heights, row by row
	 */
	Air read(
			final long firstX, final long firstZ, final int width, final int depth,
			final double[] ground) {
		Air air = new Air(width / airCells, depth / airCells, airCells);

		tiles.read(firstX, firstZ, width, depth, (tile, from, to) -> {
			ground[to] = tile.ground[from];

			if (from % TILE_NODES % airCells == 0 && from / TILE_NODES % airCells == 0) {
				int source = tile.air.block(from);
				int target = air.block(to);
				air.rain()[target] = tile.air.rain()[source];
				air.dryness()[target] = tile.air.dryness()[source];
				air.celsius()[target] = tile.air.celsius()[source];
			}
		});

		return air;
	}
}
