package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.climate.Moisture;
import com.fury.terramax.core.climate.MoistureField;
import com.fury.terramax.core.climate.TemperatureField;
import com.fury.terramax.core.fluvial.LakeSquare.Air;
import com.fury.terramax.core.fluvial.LakeSquare.Lake;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.SharedResults;
import com.fury.terramax.core.util.SharedTiles;
import java.util.Arrays;
import java.util.List;
import java.util.function.IntToDoubleFunction;
import java.util.stream.IntStream;

/**
 * The lakes of the world above the sea, behind one lookup.
 *
 * <p>{@link LakeSquare} finds them square by square. A lake can reach into the squares around its
 * own, so the map of a square gathers the lakes of all nine.
 */
final class LakeMap {
	/** Squares of ground held: enough for a few maps side by side. */
	private static final int GROUND_KEPT = 200;

	/** Cells past its shore at which a lake's level is still known, so that a shore can be found. */
	private static final int REACH = 1;

	private static final int NEAR = 1;
	private static final int ACROSS = 2 * NEAR + 1;

	/** Rivers over the ground a lake may stand on. */
	@FunctionalInterface
	interface RiverFlow {
		/** The rivers of one area, which must be the same for every asker of that place. */
		RiverArea areaAt(double worldX, double worldZ);
	}

	private final HeightField uplift;
	private final MoistureField moisture;
	private final TemperatureField temperature;
	private final RiverFlow rivers;
	private final DrainageSettings settings;
	private final LakeSettings lakes;
	private final double cell;
	private final int square;
	private final int margin;

	private final SharedTiles<double[]> ground;
	private final SharedResults<List<Lake>> found;

	/** Level at each cell of a square, or null where it has no lake. */
	private final SharedResults<Levels> maps;

	private record Levels(float[] levels) {
	}

	LakeMap(
			final HeightField uplift, final MoistureField moisture,
			final TemperatureField temperature, final RiverFlow rivers,
			final DrainageSettings settings) {
		this.uplift = uplift;
		this.moisture = moisture;
		this.temperature = temperature;
		this.rivers = rivers;
		this.settings = settings;
		this.lakes = settings.lakes();
		this.cell = lakes.cellBlocks();
		this.square = lakes.squareCells();
		this.margin = lakes.marginCells();
		this.found = new SharedResults<>(lakes.squaresKept());
		this.maps = new SharedResults<>(lakes.squaresKept());
		this.ground = new SharedTiles<>(square, GROUND_KEPT, (firstX, firstZ, side) -> {
			double[] heights = new double[side * side];

			for (int c = 0; c < heights.length; c++) {
				heights[c] = uplift.heightAt(
						middle(firstX + c % side), middle(firstZ + c / side));
			}

			return heights;
		});
	}

	private double middle(final long cellNumber) {
		return (cellNumber + 0.5) * cell;
	}

	/**
	 * Water level of the lake a point lies in or right beside, or {@link DrainageSample#NO_LAKE}.
	 * There is water where the ground is lower.
	 */
	double levelAt(final double worldX, final double worldZ) {
		long cellX = (long) Math.floor(worldX / cell);
		long cellZ = (long) Math.floor(worldZ / cell);
		long x = Math.floorDiv(cellX, square);
		long z = Math.floorDiv(cellZ, square);
		float[] levels = maps.at(x, z, () -> new Levels(map(x, z))).levels;

		return levels == null ? DrainageSample.NO_LAKE
				: levels[(int) (cellZ - z * square) * square + (int) (cellX - x * square)];
	}

	private float[] map(final long x, final long z) {
		// The ground under this square's lakes and all that decides how they fill.
		int reach = NEAR * square + margin;
		int side = square + 2 * reach;
		double[] heights = new double[side * side];
		ground.read(x * square - reach, z * square - reach, side,
				(tile, from, to) -> heights[to] = tile[from]);

		// One after the other: each is worked out on all threads.
		RiverArea[] areas = new RiverArea[ACROSS * ACROSS];

		for (int k = 0; k < areas.length; k++) {
			areas[k] = rivers.areaAt(
					middleOfSquare(x + k % ACROSS - NEAR), middleOfSquare(z + k / ACROSS - NEAR));
		}

		List<List<Lake>> around = IntStream.range(0, areas.length).parallel()
				.mapToObj(k -> found.at(x + k % ACROSS - NEAR, z + k / ACROSS - NEAR,
						() -> lakesOf(x + k % ACROSS - NEAR, z + k / ACROSS - NEAR, areas[k],
								heights, side, k % ACROSS * square, k / ACROSS * square)))
				.toList();
		float[] levels = null;

		for (int k = 0; k < around.size(); k++) {
			for (Lake lake : around.get(k)) {
				levels = draw(lake, levels, (k % ACROSS - NEAR) * square - margin,
						(k / ACROSS - NEAR) * square - margin);
			}
		}

		return levels;
	}

	private double middleOfSquare(final long number) {
		return (number + 0.5) * lakes.squareBlocks();
	}

	/**
	 * @param around  heights of a larger square of ground
	 * @param side    cells along it
	 * @param offsetX column of it at which the lattice of this square begins
	 */
	private List<Lake> lakesOf(
			final long x, final long z, final RiverArea area,
			final double[] around, final int side, final int offsetX, final int offsetZ) {
		int across = square + 2 * margin;
		FlowLattice flow = new FlowLattice(across, across, cell,
				(x * square - margin) * cell, (z * square - margin) * cell);
		double[] heights = new double[flow.size()];

		for (int row = 0; row < across; row++) {
			System.arraycopy(around, (offsetZ + row) * side + offsetX,
					heights, row * across, across);
		}

		IntToDoubleFunction riverFlow = i -> area.flowAt(
				flow.worldX(flow.cellX(i)), flow.worldZ(flow.cellZ(i)));

		return LakeSquare.find(flow, heights, airOver(flow, heights), riverFlow, settings);
	}

	private Air airOver(final FlowLattice flow, final double[] heights) {
		int size = lakes.airCells();
		int side = flow.width() / size;
		Air air = new Air(side, size,
				new double[side * side], new double[side * side], new double[side * side]);

		for (int block = 0; block < side * side; block++) {
			int cellX = block % side * size + size / 2;
			int cellZ = block / side * size + size / 2;
			double worldX = flow.worldX(cellX);
			double worldZ = flow.worldZ(cellZ);
			Moisture here = moisture.at(worldX, worldZ);
			air.rain()[block] = Math.max(0.0, here.precipitation());
			air.dryness()[block] = Math.max(0.0, here.saturation() * (1.0 - here.humidity()));
			air.celsius()[block] = temperature.at(worldX, worldZ,
					Math.max(0.0, heights[flow.index(cellX, cellZ)]));
		}

		return air;
	}

	/** Adds a lake to a map. Where two lie side by side, the higher holds the ground between them. */
	private float[] draw(
			final Lake lake, final float[] map, final int offsetX, final int offsetZ) {
		int across = square + 2 * margin;
		float[] levels = map;

		for (int i : lake.cells()) {
			int cellX = i % across + offsetX;
			int cellZ = i / across + offsetZ;

			for (int z = Math.max(0, cellZ - REACH); z <= Math.min(square - 1, cellZ + REACH); z++) {
				for (int x = Math.max(0, cellX - REACH); x <= Math.min(square - 1, cellX + REACH); x++) {
					if (levels == null) {
						levels = new float[square * square];
						Arrays.fill(levels, Float.NEGATIVE_INFINITY);
					}

					levels[z * square + x] = Math.max(levels[z * square + x], (float) lake.level());
				}
			}
		}

		return levels;
	}
}
