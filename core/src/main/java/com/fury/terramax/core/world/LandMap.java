// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.terrain.TerrainColumn;
import com.fury.terramax.core.watch.LandStep;
import com.fury.terramax.core.watch.Making;
import com.fury.terramax.core.watch.Relief;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.ToIntFunction;

/**
 * A map of land that is being made, shaded from above, for a player who waits for it.
 *
 * <p>It begins as the bare uplift. Each piece of land takes its place as soon as there is anything
 * to see of it, and the heights shown follow the real ones smoothly. Reads what is there and never
 * has anything solved. Not safe to share between threads.
 */
public final class LandMap {
	/** Blocks between the uplift heights the map begins with. A place takes long to ask about. */
	private static final double BASE_CELL = 32.0;

	/** Rounds of smoothing that leave no trace of faults and scarps narrower than the nodes can show. */
	private static final int BASE_SOFTENING = 6;

	/** Pixels along the side of the squares that water is looked up in. */
	private static final int WATER_TILE = 16;

	/** Pixels that share one biome. */
	private static final int BIOME_PIXELS = 2;

	/** Nanoseconds that one call spends on looking up water or biomes. */
	private static final long LOOKUP_NANOS = 30_000_000L;

	/** Seconds in which the heights shown come most of the way to the real ones, and colours to theirs. */
	private static final double FOLLOW_SECONDS = 0.45;
	private static final double COLOUR_SECONDS = 1.6;

	/** Blocks of height that are too little to see. */
	private static final float UNSEEN = 0.02F;

	/** How strongly slopes to the south-east are lit or shaded, and the limits of it. */
	private static final double RELIEF_SHADE = 0.9;
	private static final double DARKEST = 0.3;
	private static final double BRIGHTEST = 1.35;

	/** Height at which bare ground is palest, and depth at which water is darkest. */
	private static final double PALEST_HEIGHT = 1_300.0;
	private static final double DARKEST_DEPTH = 60.0;

	/** Red, green and blue of bare ground at the sea, at the palest, and of shallow and deep water. */
	private static final double[] LOW_GROUND = {112.0, 116.0, 92.0};
	private static final double[] HIGH_GROUND = {230.0, 220.0, 218.0};
	private static final double[] SHALLOW = {70.0, 125.0, 160.0};
	private static final double[] DEEP = {30.0, 65.0, 105.0};

	private static final int OPAQUE = 0xFF000000;

	private final TerramaxWorld world;
	private final double west;
	private final double north;
	private final int width;
	private final int depth;
	private final double cell;
	private final double spacing;
	private final ToIntFunction<String> colourOf;

	private final float[] base;
	private final float[] wanted;
	private final float[] shown;

	/** Level of lakes, or {@link DrainageSample#NO_LAKE}. */
	private final float[] lakes;
	private final boolean[] rivers;
	private final boolean[] cutOff;
	private final boolean[] waterKnown;

	/** Colour of each square of {@link #BIOME_PIXELS}, whether it has been looked up, and how many have. */
	private final int[] biomes;
	private final boolean[] biomeKnown;
	private int biomesKnown;

	/** How much of the biomes' colours shows, from 0 to 1. */
	private double coloured;

	/** The heights each piece of land was last drawn from, by its number on the map. */
	private final Relief[] drawn;
	private final boolean[] finished;
	private final long firstPieceX;
	private final long firstPieceZ;
	private final int piecesAcross;

	/**
	 * Reads the uplift, which takes a moment.
	 *
	 * @param centreX  the middle of the map, in blocks
	 * @param width    pixels from west to east
	 * @param depth    pixels from north to south
	 * @param cell     blocks to a pixel
	 * @param colourOf the colour of a biome by its name, as red, green and blue
	 */
	public LandMap(
			final TerramaxWorld world, final double centreX, final double centreZ,
			final int width, final int depth, final double cell, final ToIntFunction<String> colourOf) {
		this.world = world;
		this.west = centreX - width * cell / 2.0;
		this.north = centreZ - depth * cell / 2.0;
		this.width = width;
		this.depth = depth;
		this.cell = cell;
		this.colourOf = colourOf;
		this.spacing = world.settings().erosion().window().spacing();

		int pixels = width * depth;
		this.base = new float[pixels];
		this.lakes = new float[pixels];
		this.rivers = new boolean[pixels];
		this.cutOff = new boolean[pixels];
		this.waterKnown = new boolean[tiles(width, WATER_TILE) * tiles(depth, WATER_TILE)];
		this.biomes = new int[tiles(width, BIOME_PIXELS) * tiles(depth, BIOME_PIXELS)];
		this.biomeKnown = new boolean[biomes.length];
		Arrays.fill(lakes, (float) DrainageSample.NO_LAKE);

		this.firstPieceX = (long) Math.floor(west / spacing);
		this.firstPieceZ = (long) Math.floor(north / spacing);
		this.piecesAcross = (int) ((long) Math.floor((west + width * cell) / spacing) - firstPieceX) + 2;
		int piecesDown = (int) ((long) Math.floor((north + depth * cell) / spacing) - firstPieceZ) + 2;
		this.drawn = new Relief[piecesAcross * piecesDown];
		this.finished = new boolean[drawn.length];

		readBase(centreX, centreZ);
		this.wanted = base.clone();
		this.shown = base.clone();
	}

	private static int tiles(final int pixels, final int side) {
		return (pixels + side - 1) / side;
	}

	private void readBase(final double centreX, final double centreZ) {
		Relief uplift = Relief.of(world.uplift(), centreX, centreZ,
				Math.max(width, depth) * cell / 2.0 + BASE_CELL, BASE_CELL).softened(BASE_SOFTENING);

		for (int c = 0; c < base.length; c++) {
			base[c] = (float) uplift.smoothAt(x(c % width), z(c / width));
		}
	}

	private double x(final int i) {
		return west + (i + 0.5) * cell;
	}

	private double z(final int j) {
		return north + (j + 0.5) * cell;
	}

	/** Whether a place lies at most this many blocks off the middle of the map, along each axis. */
	public boolean isNearMiddle(final double x, final double z, final double reach) {
		return Math.abs(x - middleX()) <= reach && Math.abs(z - middleZ()) <= reach;
	}

	/** The middle of the map, in blocks. */
	public double middleX() {
		return west + width * cell / 2.0;
	}

	/** The middle of the map, in blocks. */
	public double middleZ() {
		return north + depth * cell / 2.0;
	}

	/** Pixels from north to south. */
	public int depth() {
		return depth;
	}

	/** Pixels from the map's west edge to a place. */
	public double pixelX(final double x) {
		return (x - west) / cell;
	}

	/** Pixels from the map's north edge to a place. */
	public double pixelZ(final double z) {
		return (z - north) / cell;
	}

	/**
	 * Brings the map up to date. Meant to be called several times a second.
	 *
	 * @param seconds since the last call
	 * @param landDone whether all land needed is made, so that biomes can find their ground
	 * @param pixels  takes the picture row by row, as alpha, red, green and blue
	 */
	public void paint(final double seconds, final boolean landDone, final int[] pixels) {
		readPieces();
		long until = System.nanoTime() + LOOKUP_NANOS;
		lookUpWater(until);
		lookUpBiomes(until, landDone);

		if (landDone && biomesKnown == biomes.length) {
			coloured = Math.min(1.0, coloured + seconds / COLOUR_SECONDS);
		}

		follow((float) (1.0 - Math.exp(-seconds / FOLLOW_SECONDS)));
		draw(pixels);
	}

	/** Takes over the heights of pieces of land that have changed. */
	private void readPieces() {
		boolean[] changed = new boolean[drawn.length];

		for (int p = 0; p < drawn.length; p++) {
			Optional<Making> piece = pieceAt(p);
			finished[p] = piece.isPresent() && piece.get().isFinished();
			Relief now = piece.flatMap(Making::relief).orElse(null);
			changed[p] = now != drawn[p];
			drawn[p] = now;
		}

		for (int j = 0; j < depth; j++) {
			double down = z(j) / spacing - firstPieceZ;
			int row = (int) down * piecesAcross;
			double south = smoothstep(down - (int) down);

			for (int i = 0; i < width; i++) {
				double across = x(i) / spacing - firstPieceX;
				int p = row + (int) across;

				if (changed[p] || changed[p + 1] || changed[p + piecesAcross] || changed[p + piecesAcross + 1]) {
					wanted[j * width + i] = blend(p, smoothstep(across - (int) across), south, i, j);
				}
			}
		}
	}

	private Optional<Making> pieceAt(final int p) {
		return world.watch().of(
				(firstPieceX + p % piecesAcross) * spacing, (firstPieceZ + p / piecesAcross) * spacing);
	}

	/** The four pieces around a pixel weigh what they do in the finished ground. The uplift stands in for missing ones. */
	private float blend(final int p, final double east, final double south, final int i, final int j) {
		double x = x(i);
		double z = z(j);
		double uplift = base[j * width + i];

		return (float) lerp(
				lerp(heightOf(p, x, z, uplift), heightOf(p + 1, x, z, uplift), east),
				lerp(heightOf(p + piecesAcross, x, z, uplift),
						heightOf(p + piecesAcross + 1, x, z, uplift), east), south);
	}

	private double heightOf(final int p, final double x, final double z, final double uplift) {
		return drawn[p] == null ? uplift : drawn[p].at(x, z);
	}

	private void lookUpWater(final long until) {
		int across = tiles(width, WATER_TILE);

		for (int t = 0; t < waterKnown.length && System.nanoTime() < until; t++) {
			int i = t % across * WATER_TILE;
			int j = t / across * WATER_TILE;

			if (!waterKnown[t] && areRiversKnown(i, j)
					&& areRiversKnown(Math.min(width, i + WATER_TILE) - 1, Math.min(depth, j + WATER_TILE) - 1)) {
				readWater(i, j);
				waterKnown[t] = true;
			}
		}
	}

	/** Whether the rivers of a pixel are laid out, which a piece of land has done before it takes shape. */
	private boolean areRiversKnown(final int i, final int j) {
		return world.drainage().isSolved(x(i), z(j))
				&& pieceAt(pieceOf(i, j)).filter(piece -> piece.step() != LandStep.RIVERS || piece.isFinished()).isPresent();
	}

	private void readWater(final int fromI, final int fromJ) {
		for (int j = fromJ; j < Math.min(depth, fromJ + WATER_TILE); j++) {
			for (int i = fromI; i < Math.min(width, fromI + WATER_TILE); i++) {
				int c = j * width + i;
				lakes[c] = (float) world.drainage().lakeSurfaceAt(x(i), z(j));
				cutOff[c] = world.drainage().isCutOff(x(i), z(j));
				RiverSample river = world.drainage().riversBeside(x(i), z(j)).at(x(i), z(j));
				// A river narrower than a pixel would show as dots.
				rivers[c] = river.onWater() || river.edge() < cell / 2.0;
			}
		}
	}

	/** Looks up biomes where the land is finished, and everywhere once no more will be. */
	private void lookUpBiomes(final long until, final boolean landDone) {
		int across = tiles(width, BIOME_PIXELS);

		for (int b = 0; b < biomes.length && biomesKnown < biomes.length; b++) {
			int i = Math.min(width - 1, b % across * BIOME_PIXELS + BIOME_PIXELS / 2);
			int j = Math.min(depth - 1, b / across * BIOME_PIXELS + BIOME_PIXELS / 2);

			if (biomeKnown[b] || !landDone && !isFinished(i, j)) {
				continue;
			}

			if (System.nanoTime() >= until) {
				return;
			}

			biomes[b] = biomeColourAt(i, j);
			biomeKnown[b] = true;
			biomesKnown++;
		}
	}

	/** Whether all four pieces of land around a pixel are finished. */
	private boolean isFinished(final int i, final int j) {
		int p = pieceOf(i, j);

		return finished[p] && finished[p + 1] && finished[p + piecesAcross] && finished[p + piecesAcross + 1];
	}

	/** Number on the map of the piece of land north-west of a pixel. */
	private int pieceOf(final int i, final int j) {
		return (int) ((long) Math.floor(z(j) / spacing) - firstPieceZ) * piecesAcross
				+ (int) ((long) Math.floor(x(i) / spacing) - firstPieceX);
	}

	/** The colour of the biome a pixel will have, or 0 where that cannot be told without solving rivers. */
	private int biomeColourAt(final int i, final int j) {
		if (!world.drainage().isSolved(x(i), z(j))) {
			return 0;
		}

		TerrainColumn before = world.terrain().unerodedColumnAt(x(i), z(j));
		int c = j * width + i;
		TerrainColumn column = new TerrainColumn(wanted[c], waterOver(c, wanted[c]), before.drainage(),
				RiverSample.NONE, before.uplift(), before.margins());

		return OPAQUE | colourOf.applyAsInt(
				world.biomes().expectedAt(x(i), z(j), column, this::wantedAt).biome());
	}

	private double wantedAt(final double x, final double z) {
		int i = Math.clamp((int) Math.floor(pixelX(x)), 0, width - 1);
		int j = Math.clamp((int) Math.floor(pixelZ(z)), 0, depth - 1);

		return wanted[j * width + i];
	}

	/** Level of the lake or sea over a pixel's ground, or {@link TerrainColumn#NO_WATER}. */
	private double waterOver(final int c, final double height) {
		if (lakes[c] > height) {
			return lakes[c];
		}

		return height < 0.0 && !cutOff[c] ? 0.0 : TerrainColumn.NO_WATER;
	}

	private void follow(final float share) {
		for (int c = 0; c < shown.length; c++) {
			float left = wanted[c] - shown[c];
			shown[c] = Math.abs(left) < UNSEEN ? wanted[c] : shown[c] + left * share;
		}
	}

	private void draw(final int[] pixels) {
		int across = tiles(width, BIOME_PIXELS);

		for (int j = 0; j < depth; j++) {
			for (int i = 0; i < width; i++) {
				int c = j * width + i;
				double height = shown[c];
				double water = waterOver(c, height);

				if (water > height || rivers[c]) {
					pixels[c] = mix(SHALLOW, DEEP, Math.clamp((water - height) / DARKEST_DEPTH, 0.0, 1.0), 0, 0.0, 1.0);
					continue;
				}

				double east = shown[i < width - 1 ? c + 1 : c] - height;
				double south = shown[j < depth - 1 ? c + width : c] - height;
				double light = Math.clamp(1.0 + RELIEF_SHADE * (east + south)
						/ Math.sqrt(cell * cell + east * east + south * south), DARKEST, BRIGHTEST);
				int biome = biomes[j / BIOME_PIXELS * across + i / BIOME_PIXELS];
				pixels[c] = mix(LOW_GROUND, HIGH_GROUND, Math.clamp(height / PALEST_HEIGHT, 0.0, 1.0),
						biome, biome == 0 ? 0.0 : coloured, light);
			}
		}
	}

	/** @param over a colour laid over the mix of the first two, showing by {@code share} */
	private static int mix(
			final double[] from, final double[] to, final double t,
			final int over, final double share, final double light) {
		int red = channel(lerp(lerp(from[0], to[0], t), over >> 16 & 0xFF, share) * light);
		int green = channel(lerp(lerp(from[1], to[1], t), over >> 8 & 0xFF, share) * light);
		int blue = channel(lerp(lerp(from[2], to[2], t), over & 0xFF, share) * light);

		return OPAQUE | red << 16 | green << 8 | blue;
	}

	private static int channel(final double value) {
		return (int) Math.clamp(value, 0.0, 255.0);
	}
}
