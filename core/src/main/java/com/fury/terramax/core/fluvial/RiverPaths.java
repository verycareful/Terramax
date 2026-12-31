// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.core.util.FractalNoise2D;

/**
 * Takes rivers off the lattice: a smooth line through the cells that wanders, leans toward
 * lower ground and runs into the larger river.
 */
final class RiverPaths {
	private static final long SALT_EAST = 0x3C79AC492BA7B653L;
	private static final long SALT_SOUTH = 0x1C69B3F74AC4AE35L;

	/** Passes that take the steps of the lattice out of the line between cells. */
	private static final int SMOOTHING_PASSES = 6;

	/** Blocks between the points of a path. */
	private static final double POINT_SPACING = 40.0;
	private static final int LEAST_POINTS = 3;

	/** How far paths wander, and over what length. */
	private static final double WANDER = 70.0;
	private static final double WANDER_WAVELENGTH = 700.0;

	/** Steps of leaning, the blocks moved in each, and the furthest a path leans. */
	private static final int LEAN_STEPS = 60;
	private static final double LEAN_STEP = 14.0;
	private static final double LEAN_REACH = 160.0;

	/** Blocks to each side that the fall across the path is measured over, and the fall that halves the step. */
	private static final double ACROSS = 48.0;
	private static final double GENTLE_FALL = 0.03;

	/** Points at each end over which leaning sets in. */
	private static final double LEAN_ENDS = 6.0;

	/** Share of its neighbours a point takes on in each step of leaning, each side. */
	private static final double STIFFNESS = 0.3;

	/** Blocks left between a river's bank and the end of its room, and the room it always has. */
	private static final double GAP = 4.0;
	private static final double LEAST_ROOM = 20.0;

	/** Least points over which a river turns into the larger one, and points for each 40 blocks between them. */
	private static final double LEAST_TURN = 8.0;
	private static final double TURN_POINTS = 3.0;

	/** How far downstream rivers meet, in widths of the larger river and of the smaller. */
	private static final double DOWNSTREAM_OF_LARGE = 1.5;
	private static final double DOWNSTREAM_OF_SMALL = 2.0;

	/** Blocks over which a river grows from its spring to the water of its first cell. */
	private static final double SPRING = 800.0;

	/** Room for bends per block of river left before the lake it ends in. */
	private static final double SHORE_ROOM = 0.3;

	private final FractalNoise2D east;
	private final FractalNoise2D south;
	private final NearGround ground;
	private final LakeLevels lakes;

	RiverPaths(final long seed, final NearGround ground, final LakeLevels lakes) {
		this.east = FractalNoise2D.standard(seed ^ SALT_EAST, 2, WANDER_WAVELENGTH);
		this.south = FractalNoise2D.standard(seed ^ SALT_SOUTH, 2, WANDER_WAVELENGTH);
		this.ground = ground;
		this.lakes = lakes;
	}

	/** Lays the path of a river. The one it runs into must be finished. */
	void lay(final RiverStem stem) {
		double[] smoothX = smooth(stem.cellX);
		double[] smoothZ = smooth(stem.cellZ);
		double[] along = RiverStem.lengths(smoothX, smoothZ);
		int cells = smoothX.length;
		double length = along[cells - 1];
		int count = Math.max(LEAST_POINTS, (int) (length / POINT_SPACING) + 1);
		double[] lineX = new double[count];
		double[] lineZ = new double[count];
		double[] room = new double[count];
		stem.x = new double[count];
		stem.z = new double[count];
		stem.flow = new double[count];
		stem.bed = new double[count];
		int k = 0;

		for (int i = 0; i < count; i++) {
			double at = length * i / (count - 1);

			while (k < cells - 2 && along[k + 1] < at) {
				k++;
			}

			double t = Math.min(1.0, (at - along[k]) / (along[k + 1] - along[k]));
			stem.flow[i] = lerp(stem.cellFlow[k], stem.cellFlow[k + 1], t) * Math.min(1.0, at / SPRING);
			stem.bed[i] = lerp(stem.cellBed[k], stem.cellBed[k + 1], t);
			lineX[i] = lerp(stem.cellX[k], stem.cellX[k + 1], t);
			lineZ[i] = lerp(stem.cellZ[k], stem.cellZ[k + 1], t);
			room[i] = roomAt(stem, k, t);

			double x = curve(smoothX, k, t);
			double z = curve(smoothZ, k, t);
			x += WANDER * east.sample(x, z);
			z += WANDER * south.sample(x, z);

			double away = Math.hypot(x - lineX[i], z - lineZ[i]);
			double kept = away <= room[i] ? 1.0 : room[i] / away;
			stem.x[i] = lineX[i] + (x - lineX[i]) * kept;
			stem.z[i] = lineZ[i] + (z - lineZ[i]) * kept;
		}

		for (int i = 0; i < count; i++) {
			room[i] -= Math.hypot(stem.x[i] - lineX[i], stem.z[i] - lineZ[i]);
		}

		if (stem.endsInland && lakes.lakeAt(stem.x[count - 1], stem.z[count - 1], stem.basin)
				== null) {
			stem.seepAway();
		}

		double[] startX = stem.x.clone();
		double[] startZ = stem.z.clone();
		lean(stem, room);

		if (stem.into != null) {
			join(stem);
		}

		stem.baseX = stem.x.clone();
		stem.baseZ = stem.z.clone();
		stem.baseRoom = new double[stem.points()];

		for (int i = 0; i < stem.points(); i++) {
			stem.baseRoom[i] = Math.max(0.0,
					room[i] - Math.hypot(stem.x[i] - startX[i], stem.z[i] - startZ[i]));
		}

		if (!stem.reachesSea) {
			enterLakeOnce(stem);
		}
	}

	/**
	 * Keeps bends out of the lake a river ends in, and short right before its shore. A river that has
	 * reached the lake would swing back out over land otherwise.
	 */
	private void enterLakeOnce(final RiverStem stem) {
		NearGround.Reader heights = ground.reader();
		double[] along = RiverStem.lengths(stem.x, stem.z);
		int enters = stem.points();

		while (enters > 0 && LakeLevels.levelOf(lakes.lakeAt(
				stem.x[enters - 1], stem.z[enters - 1], stem.basin))
				> heights.at(stem.x[enters - 1], stem.z[enters - 1])) {
			enters--;
		}

		if (enters == stem.points()) {
			return;
		}

		for (int i = 0; i < stem.points(); i++) {
			stem.baseRoom[i] = Math.min(stem.baseRoom[i],
					SHORE_ROOM * Math.max(0.0, along[enters] - along[i]));
		}
	}

	private static double roomAt(final RiverStem stem, final int link, final double t) {
		double at = (link + t) * RiverStem.ROOM_SAMPLES;
		int s = Math.min(stem.cellRoom.length - 2, (int) at);
		double flow = lerp(stem.cellFlow[link], stem.cellFlow[link + 1], t);

		return Math.max(LEAST_ROOM, lerp(stem.cellRoom[s], stem.cellRoom[s + 1], at - s)
				- RiverSize.width(flow) / 2.0 - GAP);
	}

	private static double[] smooth(final double[] line) {
		double[] now = line.clone();

		for (int pass = 0; pass < SMOOTHING_PASSES; pass++) {
			double[] next = now.clone();

			for (int k = 1; k < now.length - 1; k++) {
				next[k] = now[k] * 0.5 + (now[k - 1] + now[k + 1]) * 0.25;
			}

			now = next;
		}

		return now;
	}

	/** A smooth curve through all points of a line (Catmull and Rom). */
	private static double curve(final double[] line, final int k, final double t) {
		double before = line[Math.max(0, k - 1)];
		double from = line[k];
		double to = line[k + 1];
		double after = line[Math.min(line.length - 1, k + 2)];

		return 0.5 * (2.0 * from + (to - before) * t
				+ (2.0 * before - 5.0 * from + 4.0 * to - after) * t * t
				+ (3.0 * from - before - 3.0 * to + after) * t * t * t);
	}

	/** Slides the path sideways, down the slope of the ground. */
	private void lean(final RiverStem stem, final double[] room) {
		NearGround.Reader heights = ground.reader();
		double[] startX = stem.x.clone();
		double[] startZ = stem.z.clone();
		int count = stem.points();
		double[] movedX = stem.x.clone();
		double[] movedZ = stem.z.clone();

		for (int step = 0; step < LEAN_STEPS; step++) {
			double[] x = stem.x;
			double[] z = stem.z;

			for (int i = 1; i < count - 1; i++) {
				double alongX = x[i + 1] - x[i - 1];
				double alongZ = z[i + 1] - z[i - 1];
				double length = Math.hypot(alongX, alongZ);
				double sideX = length == 0.0 ? 0.0 : -alongZ / length;
				double sideZ = length == 0.0 ? 0.0 : alongX / length;
				double fall = (heights.at(x[i] + sideX * ACROSS, z[i] + sideZ * ACROSS)
						- heights.at(x[i] - sideX * ACROSS, z[i] - sideZ * ACROSS)) / (2.0 * ACROSS);
				double reach = Math.min(LEAN_REACH, room[i]);
				double away = Math.hypot(x[i] - startX[i], z[i] - startZ[i]);
				double move = reach <= 0.0 ? 0.0
						: -LEAN_STEP * fall / (Math.abs(fall) + GENTLE_FALL)
								* Math.min(1.0, Math.min(i, count - 1 - i) / LEAN_ENDS)
								* Math.max(0.0, 1.0 - away / reach);
				movedX[i] = x[i] + sideX * move;
				movedZ[i] = z[i] + sideZ * move;
			}

			for (int i = 1; i < count - 1; i++) {
				x[i] = movedX[i] * (1.0 - 2.0 * STIFFNESS) + (movedX[i - 1] + movedX[i + 1]) * STIFFNESS;
				z[i] = movedZ[i] * (1.0 - 2.0 * STIFFNESS) + (movedZ[i - 1] + movedZ[i + 1]) * STIFFNESS;
			}
		}
	}

	/** Turns the last stretch into the larger river, a little downstream. */
	private static void join(final RiverStem stem) {
		RiverStem into = stem.into;
		int last = stem.points() - 1;
		int meet = 0;
		double nearest = Double.MAX_VALUE;

		for (int i = 0; i < into.points(); i++) {
			double distance = Math.hypot(into.x[i] - stem.x[last], into.z[i] - stem.z[last]);

			if (distance < nearest) {
				nearest = distance;
				meet = i;
			}
		}

		double left = DOWNSTREAM_OF_LARGE * RiverSize.width(into.flow[meet])
				+ DOWNSTREAM_OF_SMALL * RiverSize.width(stem.flow[last]);

		while (meet < into.points() - 2 && left > 0.0) {
			left -= Math.hypot(into.x[meet + 1] - into.x[meet], into.z[meet + 1] - into.z[meet]);
			meet++;
		}

		double moveX = into.x[meet] - stem.x[last];
		double moveZ = into.z[meet] - stem.z[last];
		double turn = Math.max(LEAST_TURN,
				Math.hypot(moveX, moveZ) / POINT_SPACING * TURN_POINTS);

		for (int i = 0; i <= last; i++) {
			double share = smoothstep((i - (last - turn)) / turn);
			stem.x[i] += moveX * share;
			stem.z[i] += moveZ * share;
		}

		stem.joinAt = meet;
		RiverCrossings.endWhereMeeting(stem, into);
	}
}
