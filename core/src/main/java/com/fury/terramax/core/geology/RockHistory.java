// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.geology;

import com.fury.terramax.core.util.FractalNoise2D;
import java.util.SplittableRandom;

/**
 * Finds the rock at a place from what happened there.
 *
 * <p>Beds were laid down on old crystalline rock. Where plates meet, the ground was raised
 * and the beds with it, squeezed into folds along the range, while granite rose from below.
 * What stands today is what wear has left, so the rock at a height follows from how far it
 * lies under the place the top bed would have reached. High ranges have lost their beds and
 * show the core; their feet still carry them. Volcanoes are built of their own flows instead.
 *
 * <p>A pure function of position and the world seed.
 */
public final class RockHistory {
	private static final long SALT_BEDS = 0x3C6EF372L;
	private static final long SALT_FLOWS = 0xBB67AE85L;
	private static final long SALT_FOLD = 0x510E527FL;
	private static final long SALT_GRANITE = 0x9B05688CL;
	private static final long SALT_CORE = 0x1F83D9ABL;
	private static final long SALT_BURIAL = 0x5BE0CD19L;
	private static final long SALT_SAG = 0xCBBB9D5DL;
	private static final long SALT_BASIN = 0x629A292AL;

	/** Depth of all the beds together, where they are deepest. */
	private static final double BEDS_THICKNESS = 1_000.0;

	/**
	 * Depth of the beds on ground that was not raised, and how far that varies. Raised ground
	 * has as much more as it was raised, so that valleys cut into it stay in the beds.
	 */
	private static final double FLAT_BEDS_THICKNESS = 520.0;
	private static final double FLAT_BEDS_RANGE = 500.0;

	/** Depth of a volcano's flows. */
	private static final double FLOWS_THICKNESS = 4_000.0;

	/** Blocks worn off a fully squeezed range for each block the margin raised it. */
	private static final double WORN_SHARE = 0.8;

	/** Height of the folds, and the relief from one to the next, which runs across a range. */
	private static final double FOLD_HEIGHT = 130.0;
	private static final double FOLD_RELIEF = 430.0;
	private static final double FULL_FOLD_RELIEF = 700.0;
	private static final double FOLD_WANDER = 7.0;
	private static final double SAG_HEIGHT = 90.0;

	/** Depth of the beds the land was cut to before it was raised, and how far that varies. */
	private static final double BURIAL = 200.0;
	private static final double BURIAL_RANGE = 400.0;

	/** Depth of the granite's roof, how much squeezing raises it, and how far it varies. */
	private static final double GRANITE_DEPTH = 1_750.0;
	private static final double GRANITE_RISE = 500.0;
	private static final double GRANITE_RANGE = 1_500.0;

	/** Core noise above which the old rock is schist rather than gneiss. */
	private static final float SCHIST_FROM = 0.16f;

	private static final double VOLCANIC_SHARE = 0.5;

	private final Beds sediments;
	private final Beds flows;
	private final FractalNoise2D fold;
	private final FractalNoise2D sag;
	private final FractalNoise2D granite;
	private final FractalNoise2D core;
	private final FractalNoise2D burial;
	private final FractalNoise2D basin;

	public RockHistory(final long seed) {
		this.sediments = Beds.sediments(new SplittableRandom(seed ^ SALT_BEDS), BEDS_THICKNESS);
		this.flows = Beds.flows(new SplittableRandom(seed ^ SALT_FLOWS), FLOWS_THICKNESS);
		this.fold = FractalNoise2D.standard(seed ^ SALT_FOLD, 3, 1_700.0);
		this.sag = FractalNoise2D.standard(seed ^ SALT_SAG, 3, 700.0);
		this.granite = FractalNoise2D.standard(seed ^ SALT_GRANITE, 4, 2_600.0);
		this.core = FractalNoise2D.standard(seed ^ SALT_CORE, 3, 700.0);
		this.burial = FractalNoise2D.standard(seed ^ SALT_BURIAL, 2, 9_000.0);
		this.basin = FractalNoise2D.standard(seed ^ SALT_BASIN, 2, 14_000.0);
	}

	/**
	 * What the plates did to a place.
	 *
	 * @param uplift       height the ground was raised to
	 * @param marginRelief the part of it that plate margins raised
	 * @param squeezed     how hard they pressed the crust together, 0 to 1
	 * @param volcanic     share of the ground that volcanoes built, 0 to 1
	 */
	public record Events(double uplift, double marginRelief, double squeezed, double volcanic) {
	}

	/** The rocks under one place. */
	public RockColumn columnAt(final double x, final double z, final Events events) {
		double relief = Math.max(0.0, events.marginRelief());
		double folded = Math.min(1.0, events.squeezed() * relief / FULL_FOLD_RELIEF);
		double top = events.uplift() + BURIAL + BURIAL_RANGE * burial.sample(x, z)
				+ WORN_SHARE * events.squeezed() * relief
				+ FOLD_HEIGHT * folded * Math.sin(2.0 * Math.PI * relief / FOLD_RELIEF
						+ FOLD_WANDER * fold.sample(x, z))
				+ SAG_HEIGHT * sag.sample(x, z);

		if (events.volcanic() > VOLCANIC_SHARE) {
			return new RockColumn(this, (float) top, Float.POSITIVE_INFINITY,
					Float.POSITIVE_INFINITY, Rock.LAVA);
		}

		double bedsThickness = Math.min(BEDS_THICKNESS, Math.max(0.0, events.uplift())
				+ FLAT_BEDS_THICKNESS + FLAT_BEDS_RANGE * basin.sample(x, z));

		return new RockColumn(this, (float) top, (float) bedsThickness,
				(float) (GRANITE_DEPTH - GRANITE_RISE * events.squeezed()
						+ GRANITE_RANGE * granite.sample(x, z)),
				core.sample(x, z) > SCHIST_FROM ? Rock.SCHIST : Rock.GNEISS);
	}

	/**
	 * The rock at a depth under the top bed.
	 *
	 * @param coreDepth depth at which the beds end
	 * @param core      what lies under the beds, or lava for a volcano, which has none
	 */
	Rock rockAt(final double depth, final double coreDepth, final double graniteDepth,
			final Rock core) {
		if (core == Rock.LAVA) {
			return flows.at(depth);
		}

		if (depth > graniteDepth) {
			return Rock.GRANITE;
		}

		return depth > coreDepth ? core : sediments.at(depth);
	}
}
