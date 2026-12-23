package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.fluvial.ChannelNetwork.Segment;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;

/** Where the channels of a routed lattice run, and how low their beds lie. */
final class ChannelCourses {
	/** Passes of position smoothing applied to channel paths. */
	static final int SMOOTHING_PASSES = 3;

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
			channel[i] = flow.surface(i) > settings.baseLevelY()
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
		double[] pointX = new double[size];
		double[] pointZ = new double[size];

		for (int i = 0; i < size; i++) {
			pointX[i] = flow.worldX(flow.cellX(i));
			pointZ[i] = flow.worldZ(flow.cellZ(i));
		}

		smoothPaths(pointX, pointZ);
		List<Segment> segments = new ArrayList<>();

		for (int i = 0; i < size; i++) {
			int next = flow.downstream(i);

			if (!channel[i] || next < 0 || !channel[next]
					|| !square.holds(flow, i) && !square.holds(flow, next)) {
				continue;
			}

			segments.add(new Segment(
					pointX[i], pointZ[i], pointX[next], pointZ[next],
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

		for (int rank = 0; rank < size; rank++) {
			int i = processOrder[rank];
			int next = flow.downstream(i);

			// What reaches a dry pan or the end of a closed basin goes no further down.
			if (next < 0 || water.isSink(i) || water.isPlaya(i)) {
				channelProfile[i] = Math.max(flow.surface(i), water.level(i));
				continue;
			}

			boolean straight = flow.cellX(i) == flow.cellX(next)
					|| flow.cellZ(i) == flow.cellZ(next);
			double run = straight ? spacing : diagonal;
			double discharge = Math.max(MIN_PROFILE_FLOW, flow.accumulated(i));
			double slope = settings.channelGradientScale()
					* Math.pow(discharge, -settings.slopeAreaExponent());

			channelProfile[i] = Math.max(channelProfile[next] + run * slope, water.level(i));
		}

		return channelProfile;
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
	 * downstream neighbours removes the steps while moving the path less than half a
	 * cell, so the channel stays in the valley the routing put it in.
	 */
	private void smoothPaths(
			final double[] pointX, final double[] pointZ) {
		int size = flow.size();
		int[] upstream = new int[size];
		Arrays.fill(upstream, -1);

		// One upstream neighbour is enough to smooth against, and the largest is the
		// one the channel visually continues from.
		double[] bestFlow = new double[size];

		for (int i = 0; i < size; i++) {
			int next = flow.downstream(i);

			if (!channel[i] || next < 0 || !channel[next]) {
				continue;
			}

			if (flow.accumulated(i) > bestFlow[next]) {
				bestFlow[next] = flow.accumulated(i);
				upstream[next] = i;
			}
		}

		double[] nextX = new double[size];
		double[] nextZ = new double[size];

		for (int pass = 0; pass < SMOOTHING_PASSES; pass++) {
			System.arraycopy(pointX, 0, nextX, 0, size);
			System.arraycopy(pointZ, 0, nextZ, 0, size);

			for (int i = 0; i < size; i++) {
				int down = flow.downstream(i);
				int up = upstream[i];

				if (!channel[i] || down < 0 || !channel[down] || up < 0) {
					continue;
				}

				nextX[i] = pointX[i] * 0.5 + (pointX[up] + pointX[down]) * 0.25;
				nextZ[i] = pointZ[i] * 0.5 + (pointZ[up] + pointZ[down]) * 0.25;
			}

			System.arraycopy(nextX, 0, pointX, 0, size);
			System.arraycopy(nextZ, 0, pointZ, 0, size);
		}
	}
}
