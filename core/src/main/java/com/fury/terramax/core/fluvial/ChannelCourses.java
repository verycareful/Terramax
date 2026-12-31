// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.fluvial.ChannelNetwork.Segment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** Where the channels of a routed lattice run, and how low their beds lie. */
final class ChannelCourses {
	/** Passes of position smoothing applied to channel paths. */
	static final int SMOOTHING_PASSES = 6;

	/**
	 * Smallest flow used in the slope-area relation.
	 *
	 * <p>The relation divides by the square root of flow, so as flow approaches zero the
	 * slope approaches infinity, and a dry valley would be handed a profile far above any
	 * ground it could sit on.
	 */
	private static final double MIN_PROFILE_FLOW = 2.0e-5;

	private final FlowLattice flow;
	private final StandingWater water;
	private final DrainageSettings settings;
	private final boolean[] channel;
	private final double[] profile;

	/** @param catchment how many cells drain through each cell, itself included */
	ChannelCourses(
			final FlowLattice flow, final StandingWater water, final double[] catchment,
			final DrainageSettings settings) {
		this.flow = flow;
		this.water = water;
		this.settings = settings;
		this.channel = new boolean[flow.size()];

		for (int i = 0; i < channel.length; i++) {
			channel[i] = !water.isDrowned(i)
					&& (catchment[i] >= settings.channelCatchmentCells()
							|| flow.accumulated(i) >= settings.channelFlow());
		}

		this.profile = channelProfile();
	}

	/** How low a channel's bed lies in each cell. */
	double[] beds() {
		return IntStream.range(0, profile.length).mapToDouble(this::bedAt).toArray();
	}

	/** The pieces of channel that touch a square of cells. */
	Segment[] within(final LatticeSquare square) {
		int size = flow.size();
		int[] order = strahler();
		int[] stream = streams(order);
		Paths paths = smoothPaths();
		List<Segment> segments = new ArrayList<>();

		for (int i = 0; i < size; i++) {
			int next = flow.downstream(i);

			if (!channel[i] || next < 0 || !channel[next]
					|| !square.holds(flow, i) && !square.holds(flow, next)) {
				continue;
			}

			segments.add(new Segment(
					paths.x[paths.place[i]], paths.z[paths.place[i]],
					paths.x[paths.place[next]], paths.z[paths.place[next]],
					bedAt(i), bedAt(next),
					flow.accumulated(i), order[i], flow.worldCell(stream[i])));
		}

		return segments.toArray(Segment[]::new);
	}

	/**
	 * The channel bed: the lower of the equilibrium profile and the ground.
	 *
	 * <p>A river cannot run above its own valley, so the profile is capped at the
	 * surface. It is capped at the <i>unfilled</i> surface rather than the filled one,
	 * because inside a depression the filled level is the water and the bed is the
	 * ground beneath it. Carving to the water would turn every lake into a plateau.
	 */
	private double bedAt(final int i) {
		return Math.min(profile[i], flow.surface(i));
	}

	/**
	 * The elevation each channel would settle at, integrated upstream from its outlet.
	 *
	 * <p><b>This is what makes rivers cut.</b> A bed read off the uplift surface could never
	 * lie below it.
	 *
	 * <p>A profile integrated from base level does not know or care what the ground is
	 * doing. It rises inland at the rate the slope-area relation gives, steeply where
	 * little water passes and gently where much does, which is why real river profiles
	 * are concave. Where uplift stands far above it the river has a gorge to cut; where
	 * the ground already lies near it there is nothing to remove.
	 *
	 * <p>Walked in forward pop order, which reaches a cell after the cell it drains
	 * into, so the downstream elevation is always already known.
	 *
	 * <p>A lake sets the profile to its water level, so the rivers above it grade to its
	 * surface. Graded to the sea instead, they would cut below the lake they run into.
	 */
	private double[] channelProfile() {
		int size = flow.size();
		double[] channelProfile = new double[size];

		int[] processOrder = flow.processOrder();
		double spacing = flow.spacing();
		double diagonal = spacing * Math.sqrt(2.0);
		double steepest = slope(MIN_PROFILE_FLOW);

		for (int rank = 0; rank < size; rank++) {
			int i = processOrder[rank];
			int next = flow.downstream(i);

			// What reaches a dry pan or the end of a closed basin goes no further down.
			if (next < 0 || water.isPlaya(i)) {
				channelProfile[i] = Math.max(
						Math.max(flow.surface(i), water.flat(i)), water.level(i));
				continue;
			}

			boolean straight = flow.cellX(i) == flow.cellX(next)
					|| flow.cellZ(i) == flow.cellZ(next);
			double run = straight ? spacing : diagonal;
			double slope = flow.accumulated(i) <= MIN_PROFILE_FLOW
					? steepest : slope(flow.accumulated(i));

			channelProfile[i] = Math.max(channelProfile[next] + run * slope, water.level(i));
		}

		return channelProfile;
	}

	private double slope(final double discharge) {
		return settings.channelGradientScale() * Math.pow(discharge, -settings.slopeAreaExponent());
	}

	/**
	 * Strahler order, by the standard rule: two equal branches make the next order up,
	 * an unequal join keeps the larger.
	 *
	 * <p>Computed in reverse pop order, which visits every cell before the cell it
	 * drains into, so a junction always already knows what arrived at it.
	 */
	private int[] strahler() {
		int size = flow.size();
		int[] order = new int[size];
		int[] childMax = new int[size];
		int[] childMaxCount = new int[size];
		int[] processOrder = flow.processOrder();

		for (int rank = size - 1; rank >= 0; rank--) {
			int i = processOrder[rank];

			if (!channel[i]) {
				continue;
			}

			int own = childMax[i] == 0
					? 1
					: (childMaxCount[i] >= 2 ? childMax[i] + 1 : childMax[i]);
			order[i] = own;

			int next = flow.downstream(i);

			if (next < 0 || !channel[next]) {
				continue;
			}

			if (own > childMax[next]) {
				childMax[next] = own;
				childMaxCount[next] = 1;
			} else if (own == childMax[next]) {
				childMaxCount[next]++;
			}
		}

		return order;
	}

	/**
	 * Labels each channel cell with the last cell of the stream it belongs to.
	 *
	 * <p><b>Segments are not streams, and conflating them breaks the divide.</b> Standing
	 * beside a river, the two nearest <i>segments</i> are two consecutive pieces of that
	 * same river and are almost exactly equidistant, so a divide defined on segments
	 * reports itself as being everywhere. A divide is the boundary between two different
	 * streams, so the search has to be able to tell them apart.
	 *
	 * <p>A stream is a maximal run of channel cells of the same Strahler order. It ends
	 * where two equal branches meet and the order steps up, which is exactly where a
	 * real interfluve begins. So the spur between a river and its own tributary counts
	 * as a divide, which is right: that is a genuine ridge and the ground rises onto it.
	 *
	 * <p>Assigned in forward pop order, which visits a cell after the cell it drains
	 * into, so the downstream stream label is always already known.
	 */
	private int[] streams(final int[] order) {
		int size = flow.size();
		int[] stream = new int[size];
		int[] processOrder = flow.processOrder();

		for (int rank = 0; rank < size; rank++) {
			int i = processOrder[rank];

			if (!channel[i]) {
				continue;
			}

			int down = flow.downstream(i);

			stream[i] = down >= 0 && channel[down] && order[down] == order[i] ? stream[down] : i;
		}

		return stream;
	}

	/**
	 * Pulls channel paths off the eight-way lattice.
	 *
	 * <p>D8 can only step in eight directions, so a river running at any other angle
	 * comes out as a staircase. Averaging each channel point toward its upstream and
	 * downstream neighbours removes the steps while moving the path only a cell or two,
	 * so the channel stays in the valley the routing put it in.
	 */
	private Paths smoothPaths() {
		int[] cells = IntStream.range(0, channel.length).filter(i -> channel[i]).toArray();
		int[] place = new int[channel.length];
		double[] x = new double[cells.length];
		double[] z = new double[cells.length];

		for (int c = 0; c < cells.length; c++) {
			place[cells[c]] = c;
			x[c] = flow.worldX(flow.cellX(cells[c]));
			z[c] = flow.worldZ(flow.cellZ(cells[c]));
		}

		// One upstream neighbour is enough to smooth against, and the largest is the
		// one the channel visually continues from.
		int[] down = new int[cells.length];
		int[] up = new int[cells.length];
		Arrays.fill(up, -1);

		for (int c = 0; c < cells.length; c++) {
			int next = flow.downstream(cells[c]);
			down[c] = next >= 0 && channel[next] ? place[next] : -1;

			if (down[c] >= 0 && (up[down[c]] < 0
					|| flow.accumulated(cells[c]) > flow.accumulated(cells[up[down[c]]]))) {
				up[down[c]] = c;
			}
		}

		for (int pass = 0; pass < SMOOTHING_PASSES; pass++) {
			x = smoothed(x, up, down);
			z = smoothed(z, up, down);
		}

		return new Paths(place, x, z);
	}

	private static double[] smoothed(final double[] line, final int[] up, final int[] down) {
		double[] next = line.clone();

		for (int c = 0; c < line.length; c++) {
			if (up[c] >= 0 && down[c] >= 0) {
				next[c] = line[c] * 0.5 + (line[up[c]] + line[down[c]]) * 0.25;
			}
		}

		return next;
	}

	/** Where the channel runs in each channel cell, by the cell's place among them. */
	private record Paths(int[] place, double[] x, double[] z) {
	}
}
