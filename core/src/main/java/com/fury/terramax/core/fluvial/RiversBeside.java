// SPDX-License-Identifier: AGPL-3.0-only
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
import java.util.function.ToDoubleFunction;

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

	/**
	 * Height over water laid into the ground that the ground right beside it may have, how much more with
	 * each block further out, and how that steepens: by so much over half the width, within limits. Far
	 * out it is steeper than any slope, and cuts nothing.
	 */
	private static final double SIDE_LIP = 1.0;
	private static final double SIDE_RISE = 0.4;
	private static final double SIDE_STEEPENING = 1.2;
	private static final double LEAST_STEEPENING = 0.1;
	private static final double MOST_STEEPENING = 0.4;

	/** Added to that rise right at a spring, or water that starts in a steep slope would hollow it out. */
	private static final double SPRING_RISE = 4.0;

	/** Blocks added to how far each piece lies away, before that is weighed, and the power it counts by. */
	private static final double SIDE_BLUR = 1.5;
	private static final int SIDE_POWER = 4;

	/** Blocks from the bank within which water may lie in the next column. Noise makes this more than one. */
	private static final double TOUCHING = 2.5;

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

	/** Whether the steep stretches here are laid and the starts of rivers known, so that {@link #laidOn} answers at once. */
	boolean areLaid() {
		return reaches.stream().allMatch(SteepReach::isLaid)
				&& pieces.stream().allMatch(piece -> piece.head() == null || piece.head().isKnown());
	}

	private boolean hasHead() {
		return pieces.stream().anyMatch(piece -> piece.head() != null);
	}

	/**
	 * The middle of the river whose water a place lies in, if that river is still growing there and so may
	 * be narrower than planned, or null.
	 */
	double[] middleOfGrowing(final double x, final double z) {
		double[] middle = null;
		// Noise moves the bank out by this much at most.
		double least = MOST_RAGGED;

		for (Piece piece : pieces) {
			double t = piece.along(x, z);
			double away = piece.distance(x, z, t) - lerp(piece.half0(), piece.half1(), t);

			if (away < least) {
				least = away;
				middle = piece.head() == null ? null
						: new double[] {lerp(piece.x0(), piece.x1(), t), lerp(piece.z0(), piece.z1(), t)};
			}
		}

		return middle;
	}

	/**
	 * The same on finished ground. Waits for all the ground the steep stretches run over.
	 *
	 * @param streams small streams found on that ground, or null where there are none
	 * @param starts  gives half the width a large river starts with, or null to leave all as wide as planned
	 * @param uneven  as the {@code ragged} of the constructor, as there may be only streams here
	 */
	RiversBeside laidOn(
			final HeightField ground, final double x, final double z, final Piece[] streams,
			final ToDoubleFunction<RiverHead> starts, final FractalNoise2D uneven) {
		if (reaches.isEmpty() && streams == null && (starts == null || !hasHead())) {
			return this;
		}

		List<Piece> laid = new ArrayList<>(holding().pieces);

		for (SteepReach reach : reaches) {
			Piece[] near = reach.near(ground, x, z);

			if (near != null) {
				Collections.addAll(laid, near);
			}
		}

		if (starts != null) {
			laid.replaceAll(piece -> piece.head() == null ? piece
					: piece.grownFrom(starts.applyAsDouble(piece.head())));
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
		RiverSample river = sample(x, z);

		if (river.side() == RiverSample.NO_SIDE || river.onWater() || river.edge() >= TOUCHING) {
			return river;
		}

		// However low the ground beside water is cut, it still holds what lies in the next column.
		return river.withSideOver(Math.max(
				Math.max(waterAt(x - 1.0, z), waterAt(x + 1.0, z)),
				Math.max(waterAt(x, z - 1.0), waterAt(x, z + 1.0))));
	}

	private double waterAt(final double x, final double z) {
		RiverSample river = sample(x, z);

		return river.onWater() ? river.level() : Double.NEGATIVE_INFINITY;
	}

	/** The river at a place, whose sides may still be cut below the water beside them. */
	private RiverSample sample(final double x, final double z) {
		Piece nearest = null;
		double edge = Rivers.REACH;
		double nearestAlong = 0.0;
		double level = Double.POSITIVE_INFINITY;
		double bed = Double.POSITIVE_INFINITY;
		double bank = RiverSample.NO_BANK;
		double foot = RiverSample.NO_FALL;

		double sideWeights = 0.0;
		double sideLevels = 0.0;
		double sideSprings = 0.0;
		double sideOut = Double.POSITIVE_INFINITY;
		double sideHalf = 0.0;

		double uneven = pieces.isEmpty() ? 0.0 : ragged.sample(x, z);

		for (Piece piece : pieces) {
			double t = piece.along(x, z);
			double distance = piece.distance(x, z, t);
			double plain = lerp(piece.half0(), piece.half1(), t);
			double half = plain + Math.min(MOST_RAGGED, plain * BANK_RAGGED) * uneven;

			boolean sunk = piece.footing() == Footing.SUNK;

			// Water laid into a slope steps down with it, and would stand over the ground past such an edge.
			double edgeOfFall = sunk ? 0.0 : Math.min(MOST_RAGGED_FALL, plain * FALL_RAGGED) * uneven;

			if (sunk && distance - half < Rivers.REACH) {
				double out = Math.max(0.0, distance - half);
				double weight = 1.0 / Math.pow(out + SIDE_BLUR, SIDE_POWER);
				sideWeights += weight;
				sideLevels += weight * piece.level();
				sideSprings += weight * piece.spring();

				if (distance - half < sideOut) {
					sideOut = distance - half;
					sideHalf = plain;
				}
			}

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

		double out = Math.max(0.0, sideOut);
		double side = sideWeights == 0.0 ? RiverSample.NO_SIDE
				: sideLevels / sideWeights + SIDE_LIP + out * (SIDE_RISE
						+ SPRING_RISE * sideSprings / sideWeights + out
						* Math.clamp(SIDE_STEEPENING / sideHalf, LEAST_STEEPENING, MOST_STEEPENING));
		double half = lerp(nearest.half0(), nearest.half1(), nearestAlong);
		double inside = lerp(nearest.turn0(), nearest.turn1(), nearestAlong) * nearest.side(x, z) * Math.min(1.0, (edge + half) / half);

		return new RiverSample(edge, edge + half, edge < 0.0 ? level : nearest.level(), bed, bank, side,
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
