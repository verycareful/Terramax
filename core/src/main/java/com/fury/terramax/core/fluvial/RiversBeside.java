// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.fluvial.Rivers.Piece;
import com.fury.terramax.core.terrain.HeightField;
import com.fury.terramax.core.util.FractalNoise2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** What the rivers beside a place make of it. */
public final class RiversBeside {
	/** How far noise moves a bank and the edge of a fall: in half widths, and at most in blocks. */
	private static final double BANK_RAGGED = 0.35;
	private static final double MOST_RAGGED = 5.0;
	private static final double FALL_RAGGED = 0.9;
	private static final double MOST_RAGGED_FALL = 14.0;

	/** No river near. */
	public static final RiversBeside NONE = new RiversBeside(List.of(), List.of(), null);

	/** Least depth at the bank, so that water fills a block there. */
	private static final double LEAST_DEPTH = 1.0;

	/**
	 * Blocks beside the water that stand as high as it, the fall of the ground beyond them, and
	 * how it steepens with each block. Beside a tall fall the bank is a cliff, not a dam.
	 */
	private static final double BANK_WIDTH = 3.0;
	private static final double BANK_FALL = 0.5;
	private static final double BANK_STEEPENING = 0.15;
	private static final double BANK_PLUNGE = 0.1;

	/** How far noise moves the face of such a cliff, as a share of the way out to it. */
	private static final double BANK_UNEVEN = 0.7;

	/** Least of that way that is left, so that the face never folds back. */
	private static final double LEAST_WAY = 0.5;

	/** Widths above a tall fall in which nothing holds the water in. */
	private static final double FREE_WIDTHS = 1.0;

	/** Every piece of river that may have a say here. */
	private final List<Piece> pieces;

	private final FractalNoise2D ragged;

	/** Steep stretches whose pieces are among them as planned. */
	private final List<SteepReach> reaches;

	/** @param ragged noise around zero that breaks up banks and the edges of falls */
	RiversBeside(
			final List<Piece> pieces, final List<SteepReach> reaches, final FractalNoise2D ragged) {
		this.ragged = ragged;
		this.reaches = reaches;
		this.pieces = pieces;
	}

	/** Those that hold the ground, without steep stretches. */
	public RiversBeside holding() {
		return pieces.stream().allMatch(piece -> piece.footing() == Footing.HOLDS) ? this
				: new RiversBeside(pieces.stream()
						.filter(piece -> piece.footing() == Footing.HOLDS).toList(), List.of(), ragged);
	}

	/** Planned level of a steep stretch whose water a place lies in or within so many blocks of the middle of, or {@link Double#NaN}. */
	public double steepLevelAt(final double x, final double z, final double reach) {
		double lowest = Double.NaN;

		for (Piece piece : pieces) {
			if (piece.footing() != Footing.CUTS) {
				continue;
			}

			double t = piece.along(x, z);

			if (piece.distance(x, z, t) < Math.max(reach, lerp(piece.half0(), piece.half1(), t))
					&& !(piece.level() >= lowest)) {
				lowest = piece.level();
			}
		}

		return lowest;
	}

	/** Whether the steep stretches here are laid already, so that {@link #laidOn} answers at once. */
	boolean areLaid() {
		return reaches.stream().allMatch(SteepReach::isLaid);
	}

	/**
	 * The same on finished ground. Waits for all the ground the steep stretches run over.
	 *
	 * @param streams small streams found on that ground, or null where there are none
	 * @param uneven  as the {@code ragged} of the constructor, as there may be only streams here
	 */
	RiversBeside laidOn(
			final HeightField ground, final double x, final double z, final Piece[] streams,
			final FractalNoise2D uneven) {
		if (reaches.isEmpty() && streams == null) {
			return this;
		}

		List<Piece> laid = new ArrayList<>(holding().pieces);

		for (SteepReach reach : reaches) {
			Piece[] near = reach.near(ground, x, z);

			if (near != null) {
				Collections.addAll(laid, near);
			}
		}

		if (streams != null) {
			Collections.addAll(laid, streams);
		}

		return new RiversBeside(laid, List.of(), uneven);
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
		double foot = RiverSample.NO_FALL;

		double uneven = pieces.isEmpty() ? 0.0 : ragged.sample(x, z);

		for (Piece piece : pieces) {
			double t = piece.along(x, z);
			double distance = piece.distance(x, z, t);
			double plain = lerp(piece.half0(), piece.half1(), t);
			double half = plain + Math.min(MOST_RAGGED, plain * BANK_RAGGED) * uneven;

			double edgeOfFall = Math.min(MOST_RAGGED_FALL, plain * FALL_RAGGED) * uneven;

			// The river above a fall ends at its edge, banks and all.
			double pastFall = piece.lip() != null ? piece.lip().past(x, z) : Double.NEGATIVE_INFINITY;

			if (pastFall >= edgeOfFall) {
				continue;
			}

			boolean runsFree = pastFall > -FREE_WIDTHS * 2.0 * plain;

			// Water under a fall does not reach round behind it.
			if (piece.brink() != null && piece.brink().past(x, z) < edgeOfFall) {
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

				if (piece.level() < level) {
					level = piece.level();
					foot = runsFree ? piece.lip().foot() : RiverSample.NO_FALL;
				}

				bed = Math.min(bed, piece.level() - Math.max(LEAST_DEPTH, depth));
			}

			// Nothing holds the water in beside a fall: where the ground is low, it runs over.
			if (piece.footing() == Footing.HOLDS && !piece.atSea() && !piece.inLake() && !runsFree) {
				double beyond = Math.max(0.0, distance - half - BANK_WIDTH)
						* Math.max(LEAST_WAY, 1.0 + BANK_UNEVEN * uneven);
				bank = Math.max(bank,
						piece.level() - beyond
								* (BANK_FALL + beyond * (BANK_STEEPENING + BANK_PLUNGE * beyond)));
			}
		}

		if (nearest == null) {
			return RiverSample.NONE;
		}

		double half = lerp(nearest.half0(), nearest.half1(), nearestAlong);
		double inside = lerp(nearest.turn0(), nearest.turn1(), nearestAlong) * nearest.side(x, z) * Math.min(1.0, (edge + half) / half);

		return new RiverSample(edge, edge + half, edge < 0.0 ? level : nearest.level(), bed, bank,
				lerp(nearest.fall0(), nearest.fall1(), nearestAlong), inside, foot);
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
