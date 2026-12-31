// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.util.GradientNoise2D;
import java.util.Arrays;
import java.util.stream.IntStream;

/**
 * Lets rivers bend as they do on soft ground: the water wears the outside of a bend, so bends
 * grow, move downstream and in the end cut themselves off.
 *
 * <p>After Howard and Knutson (1984): each point moves sideways by its own curvature and by
 * that of the river above it, whose push fades with distance. Banks give way more in some
 * places than in others, so no two stretches look alike. A river on a steep fall stays
 * straight, and one beside high ground does not cut into it.
 *
 * <p>One instance for each river, since it holds the working arrays.
 */
final class RiverBends {
	private static final long SALT_START = 0x52DCE729DA3ED6B5L;
	private static final long SALT_BANKS = 0x38495AB5B1C7A3E1L;

	/** Steps the bends grow for. */
	private static final int STEPS = 960;

	/** Movement in a step, in widths for a full curve. More than half the point spacing (in widths) squared makes banks zigzag. */
	private static final double STEP_WIDTHS = 0.16;

	/** Weight of the river above against the place's own curve, and the widths over which its push fades. */
	private static final double PUSH = 2.5;
	private static final double PUSH_WIDTHS = 3.2;

	/** Blocks between points, in widths and at least. */
	private static final double POINT_WIDTHS = 0.6;
	private static final double LEAST_SPACING = 4.0;

	/** The same for a small stream, whose bends are too short for that. */
	private static final double STREAM_SPACING = 2.0;

	/** Shares of that spacing at which a point is dropped, and at which one is added. */
	private static final double TOO_CLOSE = 0.55;
	private static final double TOO_FAR = 1.6;

	/** Fall of the river up to which it bends freely, and from which it does not bend. */
	private static final double FREE_FALL = 0.005;
	private static final double STRAIGHT_FALL = 0.045;

	/** The same for a small stream, which winds on slopes too. */
	private static final double STREAM_FREE_FALL = 0.02;
	private static final double STREAM_STRAIGHT_FALL = 0.2;

	/** Points of the unbent path to each side that the fall is measured over. */
	private static final int FALL_POINTS = 12;

	/** Rise of the ground a width beyond the bank that begins to hold it, and that holds it for good. */
	private static final double HOLDING_RISE = 4.2;
	private static final double FIRM_RISE = 14.0;

	/** Widths a bend can move away: on firm banks, and added on soft ones. And blocks added to both. */
	private static final double FIRM_BELT = 3.0;
	private static final double SOFT_BELT = 4.5;
	private static final double BELT_BLOCKS = 25.0;

	/** Share of the belt over which bends grow freely. */
	private static final double FREE_BELT = 0.5;

	/** Points of the unbent path to each side of a point's own that it is measured against. */
	private static final int BELT_POINTS = 14;

	/** Every how many of them are looked at. They lie close together for how far bends reach. */
	private static final int BELT_STRIDE = 2;

	/** Points at each end over which bends set in. */
	private static final double ENDS = 10.0;

	/** Size of the first bends in widths, and the widths of river each spans. */
	private static final double START_WIDTHS = 0.4;
	private static final double START_LONG_SAY = 1.6;
	private static final double START_SHORT = 5.0;
	private static final double START_LONG = 13.0;

	/** How easily banks give way: in patches of this many blocks, and in ones of this many widths. */
	private static final double PATCH_BLOCKS = 1_700.0;
	private static final double PATCH_SAY = 0.7;
	private static final double REACH_WIDTHS = 22.0;
	private static final double REACH_SAY = 0.85;
	private static final double BEND_WIDTHS = 7.0;
	private static final double BEND_SAY = 0.51;
	private static final double FIRM_BELOW = -0.55;
	private static final double SOFT_ABOVE = 0.75;
	private static final double FIRMEST = 0.05;
	private static final double SOFTEST = 1.6;

	/** The same for a small stream. A patch of firm banks would keep all of it straight. */
	private static final double STREAM_FIRMEST = 0.6;

	/** Rivers this much wider, so that the belt has patches of its own. */
	private static final double BELT_PATCH_WIDTHS = 1.7;

	/** Steps between looks at how soft the banks are, and between looks for loops to cut off. */
	private static final int SOFTNESS_STEPS = 8;
	private static final int CUTOFF_STEPS = 4;

	/** Widths apart at which a loop closes, and least points in one. */
	private static final double CUTOFF_WIDTHS = 1.5;
	private static final int LOOP_POINTS = 6;

	/** Least points of a river that bends. */
	private static final int LEAST_POINTS = 8;

	/** Share of its neighbours a point takes on in each step, which keeps single points in line. */
	private static final double STIFFNESS = 0.01;

	/** Points along a path that one thread works on. A shorter path is not worth sharing out. */
	private static final int STRETCH = 1_024;

	private final RiverStem stem;
	private final NearGround ground;

	/** One for each stretch, as a reader serves one thread at a time. */
	private NearGround.Reader[] readers = new NearGround.Reader[0];
	private final GradientNoise2D startShort;
	private final GradientNoise2D startLong;
	private final GradientNoise2D patches;
	private final GradientNoise2D reaches;
	private final GradientNoise2D bends;

	/** What the unbent path says at each of its points. */
	private final double[] width;
	private final double[] ease;
	private final double[] belt;
	private final double[] water;

	/** The bending path. {@code place} says where on the unbent path a point belongs. */
	private int count;
	private double[] x;
	private double[] z;
	private double[] place;
	private double[] soft;

	/** How sharply the path turns at each point. */
	private double[] curve;

	/** First the share of the push from the point above that is left at each point, then the push there. */
	private double[] pushed;

	/** Where the next path is put together. */
	private double[] nextX;
	private double[] nextZ;
	private double[] nextPlace;
	private double[] nextSoft;

	RiverBends(final long seed, final RiverStem stem, final NearGround ground) {
		this.stem = stem;
		this.ground = ground;
		this.startShort = new GradientNoise2D(seed ^ SALT_START);
		this.startLong = new GradientNoise2D(seed ^ SALT_START + 1);
		this.patches = new GradientNoise2D(seed ^ SALT_BANKS);
		this.reaches = new GradientNoise2D(seed ^ SALT_BANKS + 1);
		this.bends = new GradientNoise2D(seed ^ SALT_BANKS + 2);

		int points = stem.points();
		this.width = new double[points];
		this.ease = new double[points];
		this.belt = new double[points];
		this.water = new double[points];
		double[] along = RiverStem.lengths(stem.x, stem.z);
		double lowest = Math.min(0.0, stem.restLevel);

		for (int i = 0; i < points; i++) {
			int above = Math.max(0, i - FALL_POINTS);
			int below = Math.min(points - 1, i + FALL_POINTS);
			water[i] = Math.max(lowest, stem.bed[i]);
			double fall = Math.max(0.0, Math.max(lowest, stem.bed[above]) - Math.max(lowest, stem.bed[below]))
					/ Math.max(1.0, along[below] - along[above]);
			width[i] = stem.widthAt(i);
			ease[i] = 1.0 - (stem.isStream() ? ramp(STREAM_FREE_FALL, STREAM_STRAIGHT_FALL, fall)
					: ramp(FREE_FALL, STRAIGHT_FALL, fall));
			belt[i] = Math.min(stem.baseRoom[i], BELT_BLOCKS + width[i] * (FIRM_BELT + SOFT_BELT
					* softness(stem.baseX[i], stem.baseZ[i], width[i] * BELT_PATCH_WIDTHS)));
		}
	}

	private static double ramp(final double from, final double to, final double value) {
		return smoothstep((value - from) / (to - from));
	}

	private double softness(final double atX, final double atZ, final double widthThere) {
		double value = PATCH_SAY * patches.sample(atX / PATCH_BLOCKS, atZ / PATCH_BLOCKS)
				+ REACH_SAY * reaches.sample(
						atX / (widthThere * REACH_WIDTHS), atZ / (widthThere * REACH_WIDTHS))
				+ BEND_SAY * bends.sample(
						atX / (widthThere * BEND_WIDTHS), atZ / (widthThere * BEND_WIDTHS));

		return lerp(stem.isStream() ? STREAM_FIRMEST : FIRMEST, SOFTEST, ramp(FIRM_BELOW, SOFT_ABOVE, value));
	}

	/** Bends the river and ends it where it first meets the larger one. */
	void run() {
		space();

		for (int step = 0; step < STEPS && count >= LEAST_POINTS; step++) {
			if (step % SOFTNESS_STEPS == 0) {
				forEachStretch(0, count, (first, end, reader) -> {
					for (int i = first; i < end; i++) {
						soft[i] = softness(x[i], z[i], width[(int) place[i]]);
					}
				});
			}

			if (step == 0) {
				start();
			} else {
				move();
			}

			respace();

			if (step % CUTOFF_STEPS == CUTOFF_STEPS - 1 || step == STEPS - 1) {
				cutOff();
			}
		}

		finish();

		if (stem.into != null) {
			RiverCrossings.endWhereMeeting(stem, stem.into);
		}
	}

	/** Works on some points of the path. */
	@FunctionalInterface
	private interface Stretch {
		void work(int first, int end, NearGround.Reader reader);
	}

	/** Shares points out between threads. What is done at one must not depend on what is done at another. */
	private void forEachStretch(final int from, final int to, final Stretch stretch) {
		int stretches = Math.max(1, (to - from + STRETCH - 1) / STRETCH);

		if (stretches > readers.length) {
			int had = readers.length;
			readers = Arrays.copyOf(readers, stretches);
			Arrays.setAll(readers, s -> s < had ? readers[s] : ground.reader());
		}

		if (stretches == 1) {
			stretch.work(from, to, readers[0]);
			return;
		}

		IntStream.range(0, stretches).parallel().forEach(s -> stretch.work(
				from + s * STRETCH, Math.min(to, from + (s + 1) * STRETCH), readers[s]));
	}

	/** Points along the unbent path, at a spacing that follows the river's width. */
	private void space() {
		double[] along = RiverStem.lengths(stem.x, stem.z);
		int last = stem.points() - 1;
		int room = (int) (along[last] / leastSpacing()) + 2;
		allocate(2 * room);
		int k = 0;

		for (double at = 0.0; at < along[last]; at += spacing(k)) {
			while (k < last - 1 && along[k + 1] < at) {
				k++;
			}

			double t = along[k + 1] == along[k] ? 0.0 : (at - along[k]) / (along[k + 1] - along[k]);
			x[count] = lerp(stem.x[k], stem.x[k + 1], t);
			z[count] = lerp(stem.z[k], stem.z[k + 1], t);
			place[count++] = k + t;
		}

		x[count] = stem.x[last];
		z[count] = stem.z[last];
		place[count++] = last;
	}

	private void allocate(final int room) {
		x = new double[room];
		z = new double[room];
		place = new double[room];
		soft = new double[room];
		curve = new double[room];
		pushed = new double[room];
		nextX = new double[room];
		nextZ = new double[room];
		nextPlace = new double[room];
		nextSoft = new double[room];
	}

	private double spacing(final int base) {
		return Math.max(leastSpacing(), width[base] * POINT_WIDTHS);
	}

	private double leastSpacing() {
		return stem.isStream() ? STREAM_SPACING : LEAST_SPACING;
	}

	/** How freely a point moves: not on a steep fall, nor beside a spring or a junction. */
	private double freedom(final int i) {
		return Math.min(1.0, Math.min(i, count - 1 - i) / ENDS) * ease[(int) place[i]] * soft[i];
	}

	/** The small unevenness that bends grow from. */
	private void start() {
		for (int i = 1; i < count - 1; i++) {
			double here = width[(int) place[i]];
			double push = (startShort.sample(x[i] / (here * START_SHORT), z[i] / (here * START_SHORT))
					+ START_LONG_SAY * startLong.sample(x[i] / (here * START_LONG), z[i] / (here * START_LONG)))
					* here * START_WIDTHS * freedom(i);
			step(i, push);
		}

		takeSteps();
	}

	/** One step of growth. */
	private void move() {
		forEachStretch(1, count - 1, (first, end, reader) -> findCurves(first, end));
		double push = 0.0;

		// The push of the river above is handed on from point to point.
		for (int i = 1; i < count - 1; i++) {
			push = push * pushed[i] + curve[i] * (1.0 - pushed[i]);
			pushed[i] = push;
		}

		forEachStretch(1, count - 1, (first, end, reader) -> {
			for (int i = first; i < end; i++) {
				double here = width[(int) place[i]];
				double freedom = freedom(i);
				step(i, freedom <= 0.0 ? 0.0 : held(reader, i, here,
						here * STEP_WIDTHS * (PUSH * pushed[i] - curve[i]) * freedom));
			}
		});
		takeSteps();
	}

	private void findCurves(final int first, final int end) {
		double aheadX = x[first] - x[first - 1];
		double aheadZ = z[first] - z[first - 1];
		double ahead = Math.sqrt(aheadX * aheadX + aheadZ * aheadZ);

		for (int i = first; i < end; i++) {
			double here = width[(int) place[i]];
			double behindX = aheadX;
			double behindZ = aheadZ;
			double behind = ahead;
			aheadX = x[i + 1] - x[i];
			aheadZ = z[i + 1] - z[i];
			ahead = Math.sqrt(aheadX * aheadX + aheadZ * aheadZ);

			// Twice the tangent of half the angle, which is the angle itself for all but the sharpest.
			double turn = 2.0 * (behindX * aheadZ - behindZ * aheadX) / Math.max(1e-9,
					behind * ahead + behindX * aheadX + behindZ * aheadZ);
			curve[i] = Math.clamp(here * 2.0 * turn / Math.max(1e-9, behind + ahead), -1.0, 1.0);
			pushed[i] = Math.exp(-behind / (PUSH_WIDTHS * here));
		}
	}

	/** Puts down where a point goes when it moves sideways. */
	private void step(final int i, final double blocks) {
		double alongX = x[i + 1] - x[i - 1];
		double alongZ = z[i + 1] - z[i - 1];
		double length = Math.max(1e-9, Math.sqrt(alongX * alongX + alongZ * alongZ));
		nextX[i] = x[i] + alongZ / length * blocks;
		nextZ[i] = z[i] - alongX / length * blocks;
	}

	private void takeSteps() {
		System.arraycopy(nextX, 1, x, 1, count - 2);
		System.arraycopy(nextZ, 1, z, 1, count - 2);
	}

	/** What is left of a movement once high ground and the end of the river's belt have their say. */
	private double held(final NearGround.Reader reader, final int i, final double here, final double move) {
		double alongX = x[i + 1] - x[i - 1];
		double alongZ = z[i + 1] - z[i - 1];
		double length = Math.max(1e-9, Math.sqrt(alongX * alongX + alongZ * alongZ));
		double outX = alongZ / length * Math.signum(move);
		double outZ = -alongX / length * Math.signum(move);
		int base = (int) place[i];
		double rise = reader.at(x[i] + outX * here, z[i] + outZ * here) - water[base];
		double left = Math.abs(move) * (1.0 - ramp(HOLDING_RISE, FIRM_RISE, rise));
		double limit = belt[base];
		double free = limit * FREE_BELT;

		// The point it belongs to is seldom the nearest, but if even that is near there is no need to look.
		if (isWithin(free, x[i] - stem.baseX[base], z[i] - stem.baseZ[base])) {
			return left * Math.signum(move);
		}

		double away = fromBase(x[i], z[i], base);

		if (away > free && fromBase(x[i] + outX * left, z[i] + outZ * left, base) > away) {
			left *= limit <= 0.0 ? 0.0 : 1.0 - ramp(free, limit, away);
		}

		return left * Math.signum(move);
	}

	private static boolean isWithin(final double reach, final double dx, final double dz) {
		return dx * dx + dz * dz <= reach * reach;
	}

	/** Distance to the unbent path near where a point belongs. */
	private double fromBase(final double atX, final double atZ, final int base) {
		double nearest = Double.MAX_VALUE;
		int end = Math.min(width.length - 1, base + BELT_POINTS);

		for (int k = Math.max(0, base - BELT_POINTS); k <= end; k += BELT_STRIDE) {
			double dx = atX - stem.baseX[k];
			double dz = atZ - stem.baseZ[k];
			nearest = Math.min(nearest, dx * dx + dz * dz);
		}

		return Math.sqrt(nearest);
	}

	/** Drops points that have come too close, adds some where they lie far apart, and evens out the rest. */
	private void respace() {
		if (2 * count + 2 > nextX.length) {
			grow(4 * count);
		}

		int kept = 1;
		nextX[0] = x[0];
		nextZ[0] = z[0];
		nextPlace[0] = place[0];
		nextSoft[0] = soft[0];

		for (int i = 1; i < count; i++) {
			double wanted = spacing((int) place[i]);
			double dx = x[i] - nextX[kept - 1];
			double dz = z[i] - nextZ[kept - 1];
			double distance = Math.sqrt(dx * dx + dz * dz);

			if (distance < wanted * TOO_CLOSE && i < count - 1) {
				continue;
			}

			if (distance > wanted * TOO_FAR) {
				nextX[kept] = (nextX[kept - 1] + x[i]) * 0.5;
				nextZ[kept] = (nextZ[kept - 1] + z[i]) * 0.5;
				nextPlace[kept] = (nextPlace[kept - 1] + place[i]) * 0.5;
				nextSoft[kept] = (nextSoft[kept - 1] + soft[i]) * 0.5;
				kept++;
			}

			nextX[kept] = x[i];
			nextZ[kept] = z[i];
			nextPlace[kept] = place[i];
			nextSoft[kept++] = soft[i];
		}

		count = kept;
		x[0] = nextX[0];
		z[0] = nextZ[0];
		x[count - 1] = nextX[count - 1];
		z[count - 1] = nextZ[count - 1];

		forEachStretch(1, count - 1, (first, end, reader) -> {
			for (int i = first; i < end; i++) {
				double stiffness = stiffness(i);
				x[i] = nextX[i] * (1.0 - 2.0 * stiffness) + (nextX[i - 1] + nextX[i + 1]) * stiffness;
				z[i] = nextZ[i] * (1.0 - 2.0 * stiffness) + (nextZ[i - 1] + nextZ[i + 1]) * stiffness;
			}
		});

		System.arraycopy(nextPlace, 0, place, 0, count);
		System.arraycopy(nextSoft, 0, soft, 0, count);
	}

	/** Where a small stream is too steep to bend, it keeps every turn that the ground gives it. */
	private double stiffness(final int i) {
		return stem.isStream() ? STIFFNESS * ease[(int) nextPlace[i]] : STIFFNESS;
	}

	private void grow(final int room) {
		double[] keptX = x;
		double[] keptZ = z;
		double[] keptPlace = place;
		double[] keptSoft = soft;
		allocate(room);
		System.arraycopy(keptX, 0, x, 0, count);
		System.arraycopy(keptZ, 0, z, 0, count);
		System.arraycopy(keptPlace, 0, place, 0, count);
		System.arraycopy(keptSoft, 0, soft, 0, count);
	}

	/** Where a loop comes back to itself, the river takes the short way. */
	private void cutOff() {
		double widest = 0.0;

		for (int i = 0; i < count; i++) {
			widest = Math.max(widest, width[(int) place[i]]);
		}

		PointSquares squares = new PointSquares(x, z, count, widest * CUTOFF_WIDTHS);
		int[] backs = new int[count];
		forEachStretch(0, count, (first, end, reader) -> {
			for (int i = first; i < end; i++) {
				backs[i] = squares.lastWithin(x[i], z[i], width[(int) place[i]] * CUTOFF_WIDTHS, x, z);
			}
		});
		int kept = 0;

		for (int i = 0; i < count; ) {
			int back = backs[i];
			nextX[kept] = x[i];
			nextZ[kept] = z[i];
			nextPlace[kept] = place[i];
			nextSoft[kept++] = soft[i];
			i = back > i + LOOP_POINTS ? back : i + 1;
		}

		if (kept < count) {
			count = kept;
			System.arraycopy(nextX, 0, x, 0, count);
			System.arraycopy(nextZ, 0, z, 0, count);
			System.arraycopy(nextPlace, 0, place, 0, count);
			System.arraycopy(nextSoft, 0, soft, 0, count);
		}
	}

	private void finish() {
		double[] flow = new double[count];
		double[] bed = new double[count];

		for (int i = 0; i < count; i++) {
			int base = Math.min(width.length - 2, (int) place[i]);
			flow[i] = lerp(stem.flow[base], stem.flow[base + 1], place[i] - base);
			bed[i] = lerp(stem.bed[base], stem.bed[base + 1], place[i] - base);
		}

		stem.x = Arrays.copyOf(x, count);
		stem.z = Arrays.copyOf(z, count);
		stem.flow = flow;
		stem.bed = bed;
	}
}
