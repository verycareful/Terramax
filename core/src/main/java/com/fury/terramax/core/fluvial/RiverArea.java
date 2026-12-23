package com.fury.terramax.core.fluvial;

import com.fury.terramax.core.fluvial.ChannelNetwork.Segment;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * The rivers and lakes of one square of the world.
 *
 * <p><b>Two areas agree on every river they share, because each holds all of it.</b> How much
 * water a river carries follows from everything upstream, and how low its bed lies from
 * everything downstream. So the solved square reaches past the area, and further still
 * until no river of the area comes from beyond its edge or ends there. What is left has the
 * same ground and the same order of working in any square that holds it, and comes out the
 * same to the last bit.
 */
public final class RiverArea {
	/**
	 * Reference vapour deficit for channel loss.
	 *
	 * <p>Air at the 15 degree reference temperature and zero humidity has a deficit of
	 * 1.0, so this is the length over which such air would take all but 1/e of a river
	 * passing through it. Real air is damper, so real losses are gentler and scale
	 * with the deficit actually present.
	 */
	private static final double CHANNEL_LOSS_LENGTH_BLOCKS = 400_000.0;

	/** Cells past the area whose channels a search from inside it can reach. */
	private static final int SEARCH_CELLS = 8;

	private final int marginCells;
	private final boolean settled;
	private final double spacing;
	private final double originX;
	private final double originZ;
	private final int side;
	private final ChannelNetwork channels;

	private final double[] lakeLevel;
	private final boolean[] terminalLake;
	private final boolean[] playa;
	private final boolean[] endorheic;

	/** Where the water of each cell ends up, as a cell of the world. At sea, the cell itself. */
	private final long[] mouth;

	private final int risingCells;

	/**
	 * How two areas describe the ground both hold.
	 *
	 * @param shared    cells and pieces of channel in it
	 * @param different those the two do not agree on
	 */
	public record Comparison(int shared, int different) {
	}

	private RiverArea(
			final FlowLattice flow, final LatticeSquare kept, final int marginCells,
			final boolean settled, final double[] rain, final double[] dryness,
			final DrainageSettings settings) {
		this.marginCells = marginCells;
		this.settled = settled;
		this.spacing = flow.spacing();
		this.originX = flow.originX() + kept.first() * spacing;
		this.originZ = flow.originZ() + kept.first() * spacing;
		this.side = kept.side();

		double[] gain = new double[flow.size()];
		double[] retention = new double[flow.size()];

		for (int i = 0; i < flow.size(); i++) {
			gain[i] = runoff(rain[i], settings.evaporationFactor() * dryness[i]);
			retention[i] = Math.exp(-spacing * dryness[i] / CHANNEL_LOSS_LENGTH_BLOCKS);
		}

		// Whether a lake spills depends on the water reaching it, and the water below it on
		// whether it spills. So flow is added up twice, the second time with the closed
		// basins passing nothing on.
		flow.accumulate(i -> gain[i], i -> retention[i]);
		StandingWater water = new StandingWater(flow, rain, dryness, settings);
		flow.accumulate(
				i -> water.isSink(i) ? 0.0 : gain[i],
				i -> water.isSink(i) ? 0.0 : retention[i]);

		double[] catchment = new double[flow.size()];
		flow.gather(
				i -> water.isSink(i) ? 0.0 : 1.0,
				i -> water.isSink(i) ? 0.0 : 1.0, catchment);

		this.channels = new ChannelNetwork(
				new ChannelCourses(flow, water, catchment, settings).within(kept),
				originX, originZ, side * spacing, settings.bucketSizeBlocks());

		int cells = side * side;
		int[] mouths = flow.mouths();
		boolean[] closed = water.endorheic();
		this.lakeLevel = new double[cells];
		this.terminalLake = new boolean[cells];
		this.playa = new boolean[cells];
		this.endorheic = new boolean[cells];
		this.mouth = new long[cells];

		for (int c = 0; c < cells; c++) {
			int i = kept.inLattice(flow, c);
			lakeLevel[c] = water.level(i);
			terminalLake[c] = water.isTerminal(i);
			playa[c] = water.isPlaya(i);
			endorheic[c] = closed[i];
			mouth[c] = flow.worldCell(
					flow.surface(i) > settings.baseLevelY() ? mouths[i] : i);
		}

		this.risingCells = (int) IntStream.range(0, cells)
				.map(c -> kept.inLattice(flow, c))
				.filter(i -> flow.downstream(i) >= 0
						&& flow.filled(flow.downstream(i)) > flow.filled(i))
				.count();
	}

	/** Solves the area with these numbers, counted in areas from the world's origin. */
	static RiverArea solve(
			final long areaX, final long areaZ, final LandNodes land,
			final DrainageSettings settings) {
		double spacing = settings.latticeBlocks();
		int areaCells = (int) Math.round(settings.areaBlocks() / spacing);
		int step = (int) Math.round(settings.areaMarginBlocks() / spacing);
		int limit = (int) Math.round(settings.areaMarginLimitBlocks() / spacing);

		for (int margin = step; ; margin += step) {
			long firstX = areaX * areaCells - margin;
			long firstZ = areaZ * areaCells - margin;
			int side = areaCells + 2 * margin;
			FlowLattice flow = new FlowLattice(
					side, side, spacing, firstX * spacing, firstZ * spacing);
			double[] rain = new double[flow.size()];
			double[] dryness = new double[flow.size()];
			land.read(firstX, firstZ, side, flow.surface(), rain, dryness);
			flow.floodFill(settings.baseLevelY());
			flow.route();

			LatticeSquare kept = new LatticeSquare(margin, areaCells).grown(SEARCH_CELLS);
			boolean settled = isSettled(flow, kept, settings.baseLevelY());

			if (settled || margin + step > limit) {
				return new RiverArea(flow, kept, margin, settled, rain, dryness, settings);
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

	/**
	 * Whether every river near a square lies inside the lattice, from its springs to its end.
	 *
	 * <p>Water may cross the edge in a wider lattice, so any river that has a cell next to an
	 * edge cell may be missing some.
	 */
	private static boolean isSettled(
			final FlowLattice flow, final LatticeSquare kept, final double baseLevel) {
		int[] mouths = flow.mouths();
		boolean[] cutOff = new boolean[flow.size()];
		LatticeSquare inside = new LatticeSquare(2, flow.width() - 4);

		for (int i = 0; i < flow.size(); i++) {
			cutOff[mouths[i]] |= !inside.holds(flow, i);
		}

		// Smoothing moves a channel by its neighbours, one cell further with each pass.
		LatticeSquare seen = kept.grown(ChannelCourses.SMOOTHING_PASSES + 1);

		return IntStream.range(0, seen.side() * seen.side())
				.map(c -> seen.inLattice(flow, c))
				.noneMatch(i -> flow.surface(i) > baseLevel && cutOff[mouths[i]]);
	}

	/** How far past the area had to be solved. */
	public double marginBlocks() {
		return marginCells * spacing;
	}

	/** False where a river of this area reached further than an area may look. */
	public boolean settled() {
		return settled;
	}

	/** Cells whose water would have to rise to leave them. Anything but 0 is a defect. */
	public int risingCells() {
		return risingCells;
	}

	/** Compares the lakes and rivers of two areas where they overlap, to the last bit. */
	public Comparison compare(final RiverArea other) {
		int offsetX = (int) Math.round((other.originX - originX) / spacing);
		int offsetZ = (int) Math.round((other.originZ - originZ) / spacing);
		int shared = 0;
		int different = 0;

		for (int z = Math.max(0, offsetZ); z < Math.min(side, side + offsetZ); z++) {
			for (int x = Math.max(0, offsetX); x < Math.min(side, side + offsetX); x++) {
				int mine = z * side + x;
				int theirs = (z - offsetZ) * side + x - offsetX;
				shared++;

				if (lakeLevel[mine] != other.lakeLevel[theirs]
						|| terminalLake[mine] != other.terminalLake[theirs]
						|| playa[mine] != other.playa[theirs]
						|| endorheic[mine] != other.endorheic[theirs]
						|| mouth[mine] != other.mouth[theirs]) {
					different++;
				}
			}
		}

		Set<Segment> all = channelsInside(other);
		Set<Segment> both = new HashSet<>(all);
		Set<Segment> theirs = other.channelsInside(this);
		all.addAll(theirs);
		both.retainAll(theirs);

		return new Comparison(shared + all.size(), different + all.size() - both.size());
	}

	/** The channels that start well inside another area as well, so that both must hold them. */
	private Set<Segment> channelsInside(final RiverArea other) {
		double border = 2.0 * spacing;
		double reach = side * spacing - border;

		return IntStream.range(0, channels.size()).mapToObj(channels::segment)
				.filter(piece -> piece.x0() > Math.max(originX, other.originX) + border
						&& piece.z0() > Math.max(originZ, other.originZ) + border
						&& piece.x0() < Math.min(originX, other.originX) + reach
						&& piece.z0() < Math.min(originZ, other.originZ) + reach)
				.collect(Collectors.toSet());
	}

	ChannelNetwork channels() {
		return channels;
	}

	/**
	 * Standing water level at a point, or {@link DrainageSample#NO_LAKE}.
	 *
	 * <p>Takes the highest level among the cell containing the point and the three after it,
	 * which extends a lake's influence one cell past its edge.
	 * That matters: the shoreline is drawn where the finished ground crosses this level,
	 * not where the lattice says the lake ends, so the level has to be available
	 * slightly outside the lake for the crossing to be found. A shoreline that followed
	 * the lattice would be a staircase with 1,000-block steps.
	 */
	double lakeSurfaceAt(final double worldX, final double worldZ) {
		int c = cellAt(worldX, worldZ);

		return Math.max(
				Math.max(lakeLevel[c], lakeLevel[c + 1]),
				Math.max(lakeLevel[c + side], lakeLevel[c + side + 1]));
	}

	/** True where this point sits on a dried-out closed basin floor. */
	boolean playaAt(final double worldX, final double worldZ) {
		return playa[cellAt(worldX, worldZ)];
	}

	/** True where this point is under a lake that never reaches its spill point. */
	boolean terminalLakeAt(final double worldX, final double worldZ) {
		return terminalLake[cellAt(worldX, worldZ)];
	}

	/** True where water at this point never reaches the sea. */
	boolean endorheicAt(final double worldX, final double worldZ) {
		return endorheic[cellAt(worldX, worldZ)];
	}

	long mouthAt(final double worldX, final double worldZ) {
		return mouth[cellAt(worldX, worldZ)];
	}

	private int cellAt(final double worldX, final double worldZ) {
		return (int) Math.floor((worldZ - originZ) / spacing) * side
				+ (int) Math.floor((worldX - originX) / spacing);
	}
}
