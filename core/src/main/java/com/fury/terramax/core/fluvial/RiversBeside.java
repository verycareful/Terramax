package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.fluvial.Rivers.Piece;
import com.fury.terramax.core.util.FractalNoise2D;
import java.util.List;

/** What the rivers beside a place make of it. */
public final class RiversBeside {
	/** How far noise moves a bank and the edge of a fall: in half widths, and at most in blocks. */
	private static final double BANK_RAGGED = 0.35;
	private static final double MOST_RAGGED = 5.0;
	private static final double FALL_RAGGED = 0.9;
	private static final double MOST_RAGGED_FALL = 14.0;

	/** No river near. */
	public static final RiversBeside NONE = new RiversBeside(List.of(), null);

	/** Least depth at the bank, so that water fills a block there. */
	private static final double LEAST_DEPTH = 1.0;

	/**
	 * Blocks beside the water that stand as high as it, the fall of the ground beyond them, and
	 * how it steepens with each block. Beside a tall fall the bank is a cliff, not a dam.
	 */
	private static final double BANK_WIDTH = 3.0;
	private static final double BANK_FALL = 0.5;
	private static final double BANK_STEEPENING = 0.15;

	/** Every piece of river that may have a say here. */
	private final List<Piece> pieces;

	private final FractalNoise2D ragged;

	/** @param ragged noise around zero that breaks up banks and the edges of falls */
	RiversBeside(final List<Piece> pieces, final FractalNoise2D ragged) {
		this.ragged = ragged;
		this.pieces = pieces;
	}

	/**
	 * The river at a place.
	 *
	 * <p>Where pieces overlap, at a fall, a bend or a junction, the lowest water counts. The
	 * banks hold the highest.
	 */
	public RiverSample at(final double x, final double z) {
		Piece nearest = null;
		double edge = Rivers.REACH;
		double nearestAlong = 0.0;
		double level = Double.POSITIVE_INFINITY;
		double bed = Double.POSITIVE_INFINITY;
		double bank = RiverSample.NO_BANK;

		double uneven = pieces.isEmpty() ? 0.0 : ragged.sample(x, z);

		for (Piece piece : pieces) {
			double t = piece.along(x, z);
			double distance = piece.distance(x, z, t);
			double plain = lerp(piece.half0(), piece.half1(), t);
			double half = plain + Math.min(MOST_RAGGED, plain * BANK_RAGGED) * uneven;

			// Water under a fall does not reach round behind it.
			if (piece.brink() != null
					&& piece.brink().past(x, z) < Math.min(MOST_RAGGED_FALL, plain * FALL_RAGGED) * uneven) {
				distance = Math.max(distance, half);
			}

			if (distance - half < edge) {
				edge = distance - half;
				nearest = piece;
				nearestAlong = t;
			}

			if (distance < half) {
				double across = distance / half;
				double depth = lerp(piece.depth0(), piece.depth1(), t) * (1.0 - across * across);
				level = Math.min(level, piece.level());
				bed = Math.min(bed, piece.level() - Math.max(LEAST_DEPTH, depth));
			}

			if (piece.level() > 0.0 && !piece.inLake()) {
				double beyond = Math.max(0.0, distance - half - BANK_WIDTH);
				bank = Math.max(bank,
						piece.level() - beyond * (BANK_FALL + BANK_STEEPENING * beyond));
			}
		}

		if (nearest == null) {
			return RiverSample.NONE;
		}

		double half = lerp(nearest.half0(), nearest.half1(), nearestAlong);
		double inside = lerp(nearest.turn0(), nearest.turn1(), nearestAlong) * nearest.side(x, z) * Math.min(1.0, (edge + half) / half);

		return new RiverSample(edge, edge + half, edge < 0.0 ? level : nearest.level(), bed, bank,
				lerp(nearest.fall0(), nearest.fall1(), nearestAlong), inside);
	}

	/**
	 * The height left once the valleys that the sea has flooded are lowered.
	 *
	 * <p>Rivers are graded to the low glacial stand, so near the coast large ones are cut below
	 * the sea, which now fills their valleys. How wide they are follows from the river's width.
	 */
	public double withDrownedValleys(final double x, final double z, final double height) {
		double lowest = height;

		for (Piece piece : pieces) {
			if (!piece.isDrowned()) {
				continue;
			}

			double t = piece.along(x, z);
			double half = lerp(piece.half0(), piece.half1(), t);
			double floor = lerp(piece.drowned0(), piece.drowned1(), t);
			lowest = Math.min(lowest, lerp(floor, height,
					smoothstep((piece.distance(x, z, t) - half) / Rivers.valley(half))));
		}

		return lowest;
	}
}
