package com.fury.terramax.core.fluvial;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntPredicate;
import java.util.function.IntToDoubleFunction;

/**
 * The flooded ground around an area, wide enough to hold every basin of the area whole.
 *
 * <p>How much water a river carries follows from everything upstream, and where it runs from
 * everything downstream. So the lattice grows, on the sides where it has to, until no river of
 * the area can come from beyond the edge or be sent another way by what lies there. What the area
 * holds is then the same in any wider lattice, to the last bit.
 *
 * @param area    the cells of the area
 * @param settled false where a basin reaches further than an area may look
 */
record WholeBasins(
		FlowLattice flow, StandingWater water, IntToDoubleFunction gain,
		IntToDoubleFunction retention, LatticeSquare area, Margins margins, boolean settled) {
	/**
	 * Reference vapour deficit for channel loss.
	 *
	 * <p>Air at the 15 degree reference temperature and zero humidity has a deficit of
	 * 1.0, so this is the length over which such air would take all but 1/e of a river
	 * passing through it. Real air is damper, so real losses are gentler and scale
	 * with the deficit actually present.
	 */
	private static final double CHANNEL_LOSS_LENGTH_BLOCKS = 400_000.0;

	/** Cells along the edge in which a river may be missing water from beyond it. */
	private static final int EDGE_CELLS = 2;

	/** How far the lattice reaches past the area on each side, in steps. */
	record Margins(int west, int east, int north, int south) {
		/** Wider on some sides by a step, where the limit allows. */
		Margins wider(final int sides, final int limit) {
			return new Margins(
					next(west, sides & Sides.WEST, limit), next(east, sides & Sides.EAST, limit),
					next(north, sides & Sides.NORTH, limit), next(south, sides & Sides.SOUTH, limit));
		}

		private static int next(final int steps, final int wanted, final int limit) {
			return wanted == Sides.NONE ? steps : Math.min(limit, steps + 1);
		}

		int widest() {
			return Math.max(Math.max(west, east), Math.max(north, south));
		}
	}

	/** The margins an area is tried with first. */
	static final Margins LEAST_MARGINS = new Margins(1, 1, 1, 1);

	/**
	 * Solves an area, with wider margins for as long as a basin is cut off.
	 *
	 * @param areaX  number of the area, counted from the world's origin
	 * @param around how far past the area its basins must be whole, in blocks
	 * @param first  margins to begin with. They change the time this takes, not the outcome
	 */
	static WholeBasins of(
			final long areaX, final long areaZ, final LandNodes land,
			final DrainageSettings settings, final double around, final Margins first) {
		int limit = (int) (settings.areaMarginLimitBlocks() / settings.areaMarginBlocks());
		Margins margins = first;

		while (true) {
			Attempt attempt = new Attempt(areaX, areaZ, land, settings, margins);
			int missing = attempt.sidesMissing((int) Math.ceil(around / settings.latticeBlocks()));
			Margins wider = margins.wider(missing, limit);

			if (wider.equals(margins)) {
				return new WholeBasins(attempt.flow, attempt.water, attempt.gain, attempt.retention,
						attempt.area, margins, missing == Sides.NONE);
			}

			margins = wider;
		}
	}

	/** The solve with one set of margins. */
	private static final class Attempt {
		private final FlowLattice flow;
		private final LatticeSquare area;
		private final Sea sea;
		private final StandingWater water;
		private final IntToDoubleFunction gain;
		private final IntToDoubleFunction retention;

		/** The sides that could change the flooded level of a cell. */
		private final byte[] doubtful;

		Attempt(
				final long areaX, final long areaZ, final LandNodes land,
				final DrainageSettings settings, final Margins margins) {
			double spacing = settings.latticeBlocks();
			int areaCells = (int) Math.round(settings.areaBlocks() / spacing);
			int step = (int) Math.round(settings.areaMarginBlocks() / spacing);
			long firstX = areaX * areaCells - margins.west * step;
			long firstZ = areaZ * areaCells - margins.north * step;

			this.area = new LatticeSquare(margins.west * step, margins.north * step, areaCells);
			this.flow = new FlowLattice(
					areaCells + (margins.west + margins.east) * step,
					areaCells + (margins.north + margins.south) * step,
					spacing, firstX * spacing, firstZ * spacing);
			Air air = land.read(firstX, firstZ, flow.width(), flow.depth(), flow.surface());
			this.sea = new Sea(flow);

			IntPredicate seaBed = i -> sea.holds(i) && flow.surface(i) <= settings.baseLevelY();
			CompletableFuture<double[]> highest = CompletableFuture.supplyAsync(() ->
					flow.highestLevels(i -> seaBed.test(i) && sea.unsureSides(i) == Sides.NONE));
			flow.floodFill(seaBed);
			flow.route(seaBed);
			this.doubtful = doubtful(highest.join());

			double[] runoff = new double[air.rain().length];
			double[] kept = new double[runoff.length];

			for (int block = 0; block < runoff.length; block++) {
				runoff[block] = settings.cellShare() * runoff(
						air.rain()[block], settings.evaporationFactor() * air.dryness()[block]);
				kept[block] = retention(air.dryness()[block], spacing);
			}

			this.gain = i -> runoff[air.block(i)];
			this.retention = i -> kept[air.block(i)];
			this.water = new StandingWater(flow, air, gain, retention, settings, sea);
		}

		private byte[] doubtful(final double[] highest) {
			int[] mouths = flow.mouths();
			byte[] sides = new byte[flow.size()];

			for (int i = 0; i < sides.length; i++) {
				if (highest[i] != flow.filled(i)) {
					// The level is too low if anywhere because water leaves where this one does.
					int way = Sides.within(flow, mouths[i], 1) | sea.unsureSides(mouths[i]);
					sides[i] = (byte) (way == Sides.NONE ? Sides.ALL : way);
				}
			}

			return sides;
		}

		/**
		 * The sides past which a river of the area may have more to it than the lattice shows.
		 *
		 * <p>Water may cross the edge in a wider lattice, so any river that has a cell close to it
		 * may be missing some. The same goes for one beside ground whose flooded level a wider
		 * lattice might raise, since water could then run the other way there. And a closed
		 * basin that may be missing water could spill in truth, so whatever lies beyond it is as
		 * doubtful.
		 */
		int sidesMissing(final int around) {
			int[] mouths = flow.mouths();
			int[] missing = new int[flow.size()];

			for (int i = 0; i < flow.size(); i++) {
				int edge = Sides.within(flow, i, EDGE_CELLS);
				missing[mouths[i]] |= sea.unsureSides(i) | (sea.holds(i) ? Sides.NONE : edge);

				if (edge == Sides.NONE && doubtful[i] != Sides.NONE) {
					for (int z = -1; z <= 1; z++) {
						for (int x = -1; x <= 1; x++) {
							missing[mouths[i + z * flow.width() + x]] |= doubtful[i];
						}
					}
				}
			}

			spread(missing, mouths, water.closedBasins());
			LatticeSquare seen = area.grown(around);
			int sides = Sides.NONE;

			for (int c = 0; c < seen.side() * seen.side(); c++) {
				int i = seen.inLattice(flow, c);
				sides |= sea.holds(i) ? Sides.NONE : missing[mouths[i]];
			}

			return sides;
		}

		private static void spread(
				final int[] missing, final int[] mouths, final List<StandingWater.Closed> closed) {
			for (boolean more = true; more; ) {
				more = false;

				for (StandingWater.Closed basin : closed) {
					if (basin.beyond() < 0) {
						continue;
					}

					int beyond = mouths[basin.beyond()];
					int both = missing[beyond] | missing[mouths[basin.floor()]];
					more |= both != missing[beyond];
					missing[beyond] = both;
				}
			}
		}
	}

	/**
	 * Runoff: rain less what evaporates before it can leave.
	 *
	 * <p><b>Turc-Pike rather than a plain subtraction.</b> Actual evaporation is bounded
	 * by two different things and which one binds depends on the climate: in a desert
	 * there is more energy than water, so nearly all the rain evaporates and runoff
	 * tends to zero; in a rainforest there is more water than energy, so runoff is the
	 * excess. {@code E = P / sqrt(1 + (P/PET)^2)} moves between those two regimes
	 * smoothly and never produces negative runoff.
	 *
	 * @param potential what would evaporate from open water
	 */
	private static double runoff(final double rain, final double potential) {
		double evaporated = potential <= 0.0
				? 0.0
				: rain / Math.sqrt(1.0 + (rain / potential) * (rain / potential));

		return Math.max(0.0, rain - evaporated);
	}

	/** Share of a river's water that is left after a stretch through dry air. */
	private static double retention(final double dryness, final double blocks) {
		return Math.exp(-blocks * dryness / CHANNEL_LOSS_LENGTH_BLOCKS);
	}
}
