// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.plate.PlateMap;
import com.fury.terramax.core.plate.PlateSample;
import com.fury.terramax.core.util.FractalNoise2D;
import com.fury.terramax.core.util.Hashing;

/**
 * Relief created at plate margins.
 *
 * <p>Returns a height offset in blocks, added to the blended crust base. The sign
 * matters: convergent margins push terrain up, divergent margins pull it down on
 * land and up on the ocean floor, and trenches go sharply negative.
 *
 * <p><b>Each margin has a type, and each type is one continuous profile read at a
 * signed distance.</b> That is what lets a range be asymmetric. Where oceanic crust
 * dives beneath continental the seaward flank is a trench and the landward one is a
 * wall, and the two are halves of a single expression rather than two expressions
 * that happen to meet.
 *
 * <p>They used to be two, and the cost of that was measured: each side chose its own
 * peak from the crust it stood on, so a subduction margin stepped by the difference
 * between an arc and a trench, and crossing any cell seam swapped the whole set of
 * margins in reach at once. Cross sections showed four vertical walls in one 12,000
 * block line, the largest a 1,340-block drop between two adjacent columns. Relief is
 * now built from {@link RangeType} and {@link PlateSample#across()}, both properties
 * of the pair of crust cells rather than of the column asking.
 */
public final class MountainRidge {
	/** Separates the two ridge fields from each other and from everything else. */
	private static final long SALT_RELIEF = 0x9E3779B185EBCA87L;
	private static final long SALT_GRAIN = 0x3C79AC492BA7B653L;

	/** Octaves in the along-range variation. Few, because it should undulate, not fizz. */
	private static final int RELIEF_OCTAVES = 3;

	/** Along-range variation wavelength, in crust spacings. */
	private static final double RELIEF_WAVELENGTH_FACTOR = 0.55;

	/**
	 * How sharply ridges are pinched.
	 *
	 * <p>{@code 1 - |noise|} already peaks along the zero crossings of the field,
	 * which is what makes a connected line of ridges rather than isolated bumps.
	 * Raising it above 1 narrows the crests and widens the valleys between them, which
	 * is the difference between rolling swells and mountains.
	 */
	private static final double GRAIN_SHARPNESS = 1.6;

	/**
	 * Where the foreland basin sits, as a fraction of the range half-width, negative
	 * being toward the plate going under.
	 *
	 * <p>Well out in front, past the foothills, because the crust is bent down by the
	 * weight of the range beside it rather than by anything standing on it. The
	 * Gangetic plain is 200km from the Himalayan crest.
	 */
	private static final double FORELAND_CENTRE = -0.72;

	/** How wide that downwarp is. Broad, because a flexure is broad. */
	private static final double FORELAND_WIDTH = 0.28;

	/** Where the foothills stand, between the basin and the mountains. */
	private static final double FOOTHILL_CENTRE = -0.40;

	/** How wide the foothill belt is. Narrow: a skirt, not a range. */
	private static final double FOOTHILL_WIDTH = 0.25;

	/**
	 * How far the wall reaches either way from the crest.
	 *
	 * <p>Narrower than the half-width, which is what leaves room for the other four
	 * zones. At the full half-width the wall would be the whole range again and the
	 * sequence would have nowhere to happen, which is the shape this replaces.
	 */
	private static final double WALL_WIDTH = 0.45;

	/**
	 * Where the trench sits on a subduction margin, as a fraction of the range
	 * half-width, negative being seaward.
	 *
	 * <p>Close to the contact rather than far out to sea, because the trench axis
	 * <i>is</i> the place the slab bends down, which is the plate contact itself.
	 */
	private static final double TRENCH_CENTRE = -0.15;

	/** How far the trench's influence reaches, as a fraction of the half-width. */
	private static final double TRENCH_WIDTH = 0.45;

	/**
	 * Where the arc crest stands, as a fraction of the half-width, inland of the
	 * contact.
	 *
	 * <p>Well inland, which is what makes the margin one-sided: a short violent rise
	 * from the coast to the crest, then a long descent the other way. The Andes do
	 * this over about 150km up and 800km down.
	 */
	private static final double ARC_CENTRE = 0.45;

	/** How far the arc's influence reaches. Wider than the trench, so the inland flank trails. */
	private static final double ARC_WIDTH = 0.55;

	/** How wide the dropped floor of a rift is, as a fraction of the half-width. */
	private static final double RIFT_FLOOR_WIDTH = 0.35;

	/** Where a rift's uplifted shoulders stand, either side of the floor. */
	private static final double RIFT_SHOULDER_CENTRE = 0.5;

	/** How wide those shoulders are. */
	private static final double RIFT_SHOULDER_WIDTH = 0.45;

	/** Decorrelates a suture's age from every other draw made against its identity. */
	private static final long SALT_SUTURE_AGE = 0x2545F4914F6CDD1DL;

	/** Keeps the suture belt field independent of the relief and grain fields. */
	private static final long SALT_SUTURE_BELT = 0x8A5CD789635D2DFFL;

	/**
	 * Wavelength of the field deciding where sutures run, in crust spacings.
	 *
	 * <p>Long, because a suture is a continental-scale feature. At 6,000-block cells
	 * this is 72,000 blocks, a little under two plate widths, so a belt crosses many
	 * cells and reads as one structure rather than as a patch.
	 */
	private static final double SUTURE_BELT_WAVELENGTH_FACTOR = 12.0;

	/**
	 * Field value above which a seam is part of a suture belt.
	 *
	 * <p>High, so belts are the exception. Most plate interior is quiet ground, which
	 * is what makes the belts worth finding.
	 */
	private static final double SUTURE_BELT_THRESHOLD = 0.55;

	/** Octaves in the belt field. Two, because a suture belt is a broad shape. */
	private static final int SUTURE_BELT_OCTAVES = 2;

	/**
	 * How quickly a belt reaches full strength past its threshold.
	 *
	 * <p>Narrow, so the belt reads as a gate rather than as a second amplitude. It
	 * still has to be a gradient rather than a step, or the edge of every belt would
	 * be a cliff.
	 */
	private static final double SUTURE_BELT_SOFTNESS = 0.06;

	/**
	 * How sharply a suture's relief falls away with age.
	 *
	 * <p>Above one, so most seams are old and nearly gone and a few are young and
	 * carry real relief. A linear draw would make the average seam a middling range
	 * and cover plate interiors in uniform corrugation, which is the diffuse
	 * interior noise this replaces, wearing a better hat.
	 */
	private static final double SUTURE_AGE_FALLOFF = 1.8;

	/**
	 * How much deeper a suture's valleys cut than any other range's, as a multiple of
	 * the shared grain depth.
	 *
	 * <p>The strongest grain of any type, because that is the one thing a worn
	 * collision has more of than a young one. Folded beds erode at different rates, so
	 * what survives is parallel ridge and valley: the Appalachians, the Urals. A young
	 * range has not had time to differentiate.
	 */
	private static final double SUTURE_GRAIN_DEPTH = 1.5;

	/**
	 * How wide a suture is, as a fraction of the ordinary range half-width.
	 *
	 * <p>Narrow, because an old range is eroded inward as well as downward. This is
	 * not a cosmetic choice: at the full half-width a suture is 3,180 blocks across
	 * while seams are 6,000 apart, so neighbouring sutures tile the continent and the
	 * result reads as ground that got higher rather than as a range that is there.
	 * Measured, loosening the belt gate to compensate pushed land from 34.5 percent of
	 * the map to 44.6 while the tallest suture still only reached y=188.
	 */
	private static final double SUTURE_WIDTH_FACTOR = 0.45;

	/** Keeps stretched provinces from landing on suture belts every time. */
	private static final long SALT_STRETCH_BELT = 0x6A09E667F3BCC909L;

	/** Wanders the fault block train along the range, so it is not a barcode. */
	private static final long SALT_FAULT_PHASE = 0xBB67AE8584CAA73BL;

	/**
	 * Wavelength of the field deciding where crust is stretched, in crust spacings.
	 *
	 * <p>Shorter than the suture belt. A suture traces one collision across a whole
	 * continent and should read as a single line; a stretched province is a patch,
	 * and the Basin and Range is about 800km across rather than 5,000 long.
	 */
	private static final double STRETCH_BELT_WAVELENGTH_FACTOR = 7.0;

	/**
	 * Field value above which a continental rift is part of a stretched province.
	 *
	 * <p>A hard threshold, unlike the suture belt's gradient, and it can be hard
	 * because it decides a <b>type</b> rather than an amount. The type is read at the
	 * margin's own midpoint, so it is constant along that margin and there is no
	 * position at which it changes. Where a stretched province abuts an ordinary rift
	 * the two margins overlap, both carry weight, and {@link #evaluate} averages their
	 * profiles: the transition is a blend between two landforms rather than a step
	 * inside one.
	 */
	private static final double STRETCH_BELT_THRESHOLD = 0.50;

	/** Octaves in the stretch field. Two, because a province is a broad shape. */
	private static final int STRETCH_BELT_OCTAVES = 2;

	/** Share of each fault block cycle that is flat basin floor. */
	private static final double FAULT_FLOOR_SHARE = 0.30;

	/** Share of each cycle spent climbing the fault scarp. */
	private static final double FAULT_SCARP_SHARE = 0.15;

	/**
	 * How far the train of blocks wanders along the range, in cycles.
	 *
	 * <p>Without it every block is a perfect stripe running the full length of the
	 * margin, which is the one thing that would give the mechanism away. A third of a
	 * cycle is enough for ranges to lens out and step sideways past each other, the way
	 * real fault blocks do, while still reading as a train.
	 */
	private static final double FAULT_PHASE_JITTER = 0.35;

	/** Wavelength of that wander, in crust spacings. */
	private static final double FAULT_PHASE_WAVELENGTH_FACTOR = 1.4;

	/**
	 * How much the wander varies across the range as well as along it.
	 *
	 * <p>Small, and bounded for a reason. This makes block spacing vary within one
	 * province, which is real, but the phase is added to {@code across / spacing} and
	 * that sum has to stay increasing or the train folds back on itself and a block ends
	 * up with two crests. At the default wavelengths the phase term contributes about
	 * three percent of the slope of the term it perturbs, so the sum stays increasing
	 * with a wide margin. Raising either this or the jitter far enough would break that,
	 * and the two multiply.
	 */
	private static final double FAULT_PHASE_SKEW = 0.15;

	/**
	 * Grain depth on fault blocks, as a multiple of the shared depth.
	 *
	 * <p>Reduced, because here the grain is competing with the landform rather than
	 * making it. Every other range gets its corrugation from noise sampled across the
	 * range; a fault block province gets its corrugation from the periodic profile, and
	 * noise at a similar wavelength would only blur the scarps that are the whole
	 * point. What is left roughens the blocks along their length, and roughens the
	 * basin floors just enough to break a long trough into separate closed basins.
	 */
	private static final double FAULT_GRAIN_DEPTH = 0.4;

	private final TerrainSettings settings;
	private final double rangeWidthBlocks;
	private final double blendWidthBlocks;
	private final double plateauBlendWidthBlocks;
	private final double faultBlockSpacingBlocks;
	private final FractalNoise2D reliefVariation;
	private final FractalNoise2D grain;
	private final FractalNoise2D sutureBelt;
	private final FractalNoise2D stretchBelt;
	private final FractalNoise2D faultPhase;

	public MountainRidge(final long seed, final TerrainSettings settings, final double crustSpacing) {
		this.settings = settings;
		this.rangeWidthBlocks = settings.rangeWidthBlocks(crustSpacing);
		this.blendWidthBlocks = settings.blendWidthBlocks(crustSpacing);
		this.plateauBlendWidthBlocks = settings.plateau().blendWidthBlocks(crustSpacing);
		this.reliefVariation = FractalNoise2D.standard(
				seed ^ SALT_RELIEF, RELIEF_OCTAVES, crustSpacing * RELIEF_WAVELENGTH_FACTOR);

		// Unit wavelength: this field is fed coordinates already divided by the
		// grain's own across and along wavelengths, which is what makes the sampling
		// anisotropic. Building it at a single wavelength would force both axes to
		// share one and there would be no grain.
		this.grain = FractalNoise2D.standard(
				seed ^ SALT_GRAIN, settings.grain().octaves(), 1.0);

		this.sutureBelt = FractalNoise2D.standard(
				seed ^ SALT_SUTURE_BELT, SUTURE_BELT_OCTAVES,
				crustSpacing * SUTURE_BELT_WAVELENGTH_FACTOR);

		this.faultBlockSpacingBlocks = settings.faultBlockSpacingBlocks(crustSpacing);

		this.stretchBelt = FractalNoise2D.standard(
				seed ^ SALT_STRETCH_BELT, STRETCH_BELT_OCTAVES,
				crustSpacing * STRETCH_BELT_WAVELENGTH_FACTOR);

		this.faultPhase = FractalNoise2D.standard(
				seed ^ SALT_FAULT_PHASE, 2,
				crustSpacing * FAULT_PHASE_WAVELENGTH_FACTOR);
	}

	/**
	 * What landform this margin builds, as opposed to what the two cells are doing.
	 *
	 * <p>{@link RangeType#of} answers the structural question from the pair alone. This
	 * adds the one thing the pair cannot know: which region it sits in. A continental
	 * rift inside a belt of stretched crust is a {@link RangeType#FAULT_BLOCK} province
	 * rather than a single torn valley, and being stretched is true of a place, not of
	 * a seam.
	 *
	 * <p>Read at the margin's <b>midpoint</b>, which is the same trick sutures use and
	 * for the same reason. Sampling the belt at the query instead would let one margin
	 * be a rift at one end and a fault block province at the other. Sampling at the
	 * midpoint makes the answer a property of the pair, so it is constant along the
	 * margin, identical from both sides, and neighbouring margins inside one belt agree
	 * and tile into a province.
	 */
	public RangeType rangeType(final PlateSample sample) {
		RangeType type = RangeType.of(sample);

		if (type != RangeType.CONTINENTAL_RIFT) {
			return type;
		}

		return beltAt(stretchBelt, sample) > STRETCH_BELT_THRESHOLD
				? RangeType.FAULT_BLOCK
				: type;
	}

	/** Reads a region field at the midpoint of the pair, where both sides agree. */
	private static double beltAt(final FractalNoise2D field, final PlateSample sample) {
		return field.sampleUnit(
				(sample.lowCrust().siteX() + sample.highCrust().siteX()) * 0.5,
				(sample.lowCrust().siteZ() + sample.highCrust().siteZ()) * 0.5);
	}

	/**
	 * Total relief at a position, combined over every plate boundary within reach.
	 *
	 * <p>Combining rather than taking the nearest boundary alone is a correctness fix,
	 * not a refinement. Where the nearest differing plate changes, the bisector jumps
	 * and so does the distance, so a nearest-only range went from full height to
	 * nothing between adjacent columns: cross sections showed vertical walls a
	 * thousand blocks tall.
	 *
	 * <p><b>A sum, divided by whichever is larger: the strongest falloff, or the
	 * total weight.</b> One expression, because three separate requirements turn out
	 * to be the same requirement, and each of the simpler forms fails one of them.
	 *
	 * <p>A plain sum is unbounded: three collision ranges meeting at a triple
	 * junction add to 4,200 blocks and terrain reached y=5,358 against a ceiling of
	 * 1,792. Dividing by the total weight fixes that and creates a worse problem,
	 * because an average is scale invariant. A margin whose weight has fallen to a
	 * ten thousandth still yields its full profile, since the weight cancels top and
	 * bottom. Measured: relief held 1,248 blocks right up to the instant such a
	 * margin was excluded, then fell to zero in a single block. That is the same
	 * cliff as before, wearing an average's clothes.
	 *
	 * <p>Scaling the average by a second falloff was the other attempt, and it
	 * applies the range's own shape twice. Every profile in {@link #profile} already
	 * reaches zero by the half-width, so multiplying by a falloff over that same
	 * width halved the height of every flank in the world.
	 *
	 * <p>The larger of the two denominators does all of it. Where one margin
	 * dominates, its falloff wins and relief is that margin's profile undiminished.
	 * Where several overlap, their weights sum past it and the result becomes an
	 * average, bounded by the tallest single contribution. Where the only margin in
	 * reach is barely a margin, the weight is small but the divisor is not, so it builds
	 * a fraction of its profile rather than all of it.
	 *
	 * <p><b>The falloff term is a weighted mean, and taking the maximum instead put
	 * 82-block walls through quiet ground.</b> A margin has two independent ways of not
	 * being here: its falloff goes to zero as the query walks away from it, and its
	 * junction weight goes to zero where a third cell takes over and its stretch of
	 * bisector stops being a real edge. The maximum saw only the first. So a margin
	 * could enter the set at a junction weight of three hundred-thousandths, add nothing
	 * to the numerator, and still hand the divisor its own falloff of 0.86 because it
	 * happened to be standing close by. Everything already there was then divided by a
	 * number that had more than doubled between one column and the next. Measured at
	 * {@code 189,388, -412,767}: relief fell from 152 to 70 in one block with the crust
	 * base unchanged, and two more sites like it were found within an hour of looking.
	 *
	 * <p>A mean weighted by the same weights the numerator uses fixes it without
	 * changing any of the four properties above, because the weights are what say how
	 * much each margin counts, and the divisor had been refusing to listen to them. A
	 * margin with no weight now has no say in the divisor either, so it arrives
	 * invisibly, which is the whole requirement this enumeration exists to meet.
	 */
	/**
	 * Everything one margin search yields.
	 *
	 * @param nearest boundary nearest this position, for callers naming the margin
	 * @param type    landform that boundary builds, which is not always derivable from
	 *                the boundary itself. Carried rather than recomputed because
	 *                {@link #rangeType} reads a noise field, so asking twice costs
	 *                twice, and because a caller outside this package has no way to
	 *                ask at all
	 * @param relief  height offset in blocks, combined over every boundary in reach
	 * @param base    crust base elevation, already blended across cell seams
	 * @param plateau height of the collision plateau here, blended across cell seams
	 *                and faded out under the wall's back slope. Not part of
	 *                {@code relief}, so a caller can tell a plateau from a range
	 * @param foothills whether this is the low belt in front of a continental collision
	 */
	public record Result(
			PlateSample nearest, RangeType type, double relief, double base, double plateau,
			boolean foothills) {
	}

	/**
	 * Evaluates relief and reports the nearest boundary, in a single pass.
	 *
	 * <p>Both in one call because the search is the expensive part of a terrain
	 * lookup and asking for them separately ran it twice: {@code plates.sample} and
	 * {@code forEachBoundary} resolve the same 25 candidate cells through the same
	 * weighted nuclei search.
	 *
	 * @param listener hears the weight of every margin that builds something here
	 */
	public Result evaluate(
			final PlateMap plates, final CollisionPlateau plateau,
			final double worldX, final double worldZ, final MarginListener listener) {
		// An array because a lambda cannot close over mutable locals: weighted relief,
		// total weight, weighted falloff, and how much of the plateau survives here.
		double[] acc = {0.0, 0.0, 0.0, 1.0};

		PlateMap.Boundaries margins = plates.forEachBoundary(
				worldX, worldZ, rangeWidthBlocks, blendWidthBlocks,
				plateau, plateauBlendWidthBlocks, boundary -> {
			RangeType type = rangeType(boundary);

			if (type == RangeType.CONTINENTAL_COLLISION) {
				acc[3] *= 1.0 - boundary.weight() * plateauSuppression(boundary);
			}
			double falloff = domeAt(boundary.boundaryDistance(), reach(type));

			if (falloff <= 0.0) {
				return;
			}

			// A worn-out suture loses its say as well as its height. Zero relief is
			// not the same as no feature: a dead seam admitted at full weight would
			// take a share of the blend from the live margin next to it and drag a
			// range down toward nothing for no reason anyone could point at.
			double presence = type == RangeType.FOSSIL_SUTURE ? survival(boundary) : 1.0;

			double weight = falloff * boundary.weight() * presence;

			if (weight <= 0.0) {
				return;
			}

			listener.accept(type, weight);

			acc[0] += weight * reliefAt(type, boundary, worldX, worldZ);
			acc[1] += weight;

			// Accumulated with the margin's own weight, so that dividing by the total
			// weight below yields the mean falloff of the margins actually building
			// something here. Taking a plain maximum instead let a margin with no
			// weight set the divisor for everybody, which is the wall this whole
			// enumeration exists to prevent.
			acc[2] += weight * falloff;
		});

		RangeType nearestType = rangeType(margins.nearest());

		return new Result(
				margins.nearest(),
				nearestType,
				combine(acc),
				margins.crustBase(),
				margins.cellField() * acc[3],
				nearestType == RangeType.CONTINENTAL_COLLISION && isFoothills(margins.nearest()));
	}

	/** Whether the foothills raise the ground here more than the wall behind them does. */
	private boolean isFoothills(final PlateSample collision) {
		double toward = collision.across() * collision.underthrustSign();

		return foothills(toward) > wall(toward);
	}

	/**
	 * How much of the plateau a collision margin holds down here, in {@code [0, 1]}.
	 *
	 * <p><b>Under the wall it holds all of it, and lets go as the back slope reaches
	 * the plain.</b> The plateau rises over exactly the width the wall's back flank
	 * falls, as the complement of the same smoothstep. Their sum is then a blend of
	 * the two heights by one weight, which moves steadily from the crest to the
	 * plateau wherever a valley cuts the wall down: no ledge and no saddle.
	 *
	 * <p><b>In front of the wall it holds all of it across the whole range width.</b>
	 * A raised cell blends across its seams, so without this the foreland basin and
	 * the foothills, which belong to the plate going under, would sit on the plateau's
	 * skirt. Releasing it at the range's own reach keeps the hold continuous, since
	 * the margin leaves the enumeration at that distance.
	 */
	private double plateauSuppression(final PlateSample boundary) {
		double toward = boundary.across() * boundary.underthrustSign();

		return toward >= 0.0
				? domeAt(toward, WALL_WIDTH * rangeWidthBlocks)
				: domeAt(-toward, rangeWidthBlocks);
	}

	/**
	 * Weighted relief over the larger of the total weight and the mean falloff.
	 *
	 * <p>Separated out because the expression is the load-bearing line of the class and
	 * had grown three clauses long inside a return.
	 */
	private static double combine(final double[] acc) {
		if (acc[1] <= 0.0) {
			return 0.0;
		}

		double meanFalloff = acc[2] / acc[1];

		return acc[0] / Math.max(meanFalloff, acc[1]);
	}

	/**
	 * What this margin builds here: its profile, scaled by how hard it is working.
	 *
	 * <p>Kept apart from the blend weight in {@link #evaluate} so several margins can
	 * be weighed against each other. Folding the weight in here instead would let a
	 * distant margin count for as much as the one underfoot.
	 */
	private double reliefAt(
			final RangeType type, final PlateSample sample,
			final double worldX, final double worldZ) {
		double peak = profile(type, sample);

		if (peak == 0.0) {
			return 0.0;
		}

		// Relative motion scales relief: plates barely converging build barely
		// anything. Magnitude is bounded by construction, so this stays in [0, 1].
		//
		// A fossil suture is exempt, and has to be. The two cells belong to one plate
		// and so have no relative motion at all, which is the definition of the type
		// rather than a reason to build nothing. Left in, it multiplied every suture
		// in the world by zero: the census reported plate interiors at a mean of -45
		// with no relief anywhere, unchanged from before they existed. Age already
		// does this job for them, through the weight.
		double motion = type == RangeType.FOSSIL_SUTURE
				? 1.0
				: Math.min(1.0, Math.abs(sample.convergence()) + sample.shear());

		// Vary height along the range so it is not a uniform wall. Without this a
		// mountain range is the same height for its entire length, which reads as
		// artificial more immediately than almost anything else.
		double variation = 1.0 + reliefVariation.sample(worldX, worldZ)
				* settings.reliefVariationFraction();

		return peak * motion * Math.max(0.0, variation) * grainFactor(type, sample);
	}

	/**
	 * Carves parallel ridges and valleys into the range envelope.
	 *
	 * <p>Sampled in the boundary's own frame with the across-axis compressed and the
	 * along-axis stretched, so every feature comes out {@code alongFactor} times
	 * longer than it is wide and aligned with the range. This is the entire mechanism:
	 * there is no ridge generator, only ordinary noise read through an anisotropic
	 * coordinate system.
	 *
	 * <p>Returns a multiplier in {@code [1 - depth, 1]}, so crests keep the full
	 * envelope height and valley floors drop to a fraction of it. Multiplicative
	 * rather than additive because a valley should cut proportionally: a 200-block
	 * range gets 200-block-scale valleys and a 1,680-block range gets deep ones,
	 * which is the erosion argument for scaling relief with local relief.
	 */
	private double grainFactor(final RangeType type, final PlateSample sample) {
		var g = settings.grain();

		// Signed across, not the magnitude. Reading the magnitude mirrored the grain
		// about the crest, so every range had matching ridges on both flanks.
		double ridged = 1.0 - Math.abs(grain.sample(
				sample.across() / g.acrossWavelength(),
				sample.alongBoundary() / g.alongWavelength()));

		double crest = Math.pow(Math.max(0.0, ridged), GRAIN_SHARPNESS);

		double depth = switch (type) {
			case FOSSIL_SUTURE -> Math.min(1.0, g.depth() * SUTURE_GRAIN_DEPTH);
			case FAULT_BLOCK -> g.depth() * FAULT_GRAIN_DEPTH;
			default -> g.depth();
		};

		return 1.0 - depth * (1.0 - crest);
	}

	/**
	 * The shape of this range, read at the query's signed distance from the margin.
	 *
	 * <p>Returns blocks, before motion scaling and grain. Sign convention: positive
	 * rises, negative drops.
	 *
	 * <p><b>One function of one signed variable, per range type.</b> That is the
	 * whole design, and it is what the previous form could not do. Choosing a peak
	 * from the crust the query happened to be standing on meant the two flanks of a
	 * subduction margin evaluated different expressions at the same point, so the
	 * surface stepped by the difference between an arc and a trench all along it.
	 * Orientation now comes from the pair, through
	 * {@link PlateSample#landwardSign()} or the margin's own hash, so a flank knows
	 * which flank it is without asking where the question came from, and continuity
	 * at the margin is a property of the expression rather than something to check.
	 */
	private double profile(final RangeType type, final PlateSample sample) {
		double across = sample.across();

		return switch (type) {
			case CONTINENTAL_COLLISION ->
					collisionProfile(across * sample.underthrustSign());

			case SUBDUCTION_ARC -> arcProfile(
					across * sample.landwardSign(),
					settings.subductionArcRise(), settings.trenchDrop());

			// Both halves are ocean, so there is no crust type to orient by. The
			// margin's own hash picks the polarity, which keeps it a property of the
			// pair and therefore identical from both sides.
			case ISLAND_ARC -> arcProfile(
					across * (((sample.marginId() >>> 17) & 1L) == 0L ? 1 : -1),
					settings.oceanicArcRise(), settings.trenchDrop());

			case CONTINENTAL_RIFT -> riftProfile(across);

			case FAULT_BLOCK -> faultBlockProfile(across, sample.alongBoundary());

			// A plume is not a margin, so no margin builds one. Reached only if a
			// caller hands this method a type it did not get from rangeType, and
			// zero is the truthful answer to what this margin builds.
			case HOTSPOT -> 0.0;

			case OCEANIC_RIDGE -> settings.oceanicRidgeRise() * dome(Math.abs(across));

			case TRANSFORM -> settings.transformRelief() * dome(Math.abs(across));

			// A worn-down collision: the same symmetric dome, lower. Age is not applied
			// here. It scales this margin's weight in evaluate instead, which decays
			// the height by exactly the same factor while also taking away the
			// influence of a seam that is no longer a feature. Applying it in both
			// places squares it.
			case FOSSIL_SUTURE -> settings.fossilSutureRise()
					* domeAt(Math.abs(across), reach(RangeType.FOSSIL_SUTURE));

			// A quiet coast builds nothing, and that is the whole of its character.
			case PASSIVE_MARGIN -> 0.0;
		};
	}

	/**
	 * The front four zones of a continental collision, in one expression.
	 *
	 * <p><b>A collision is a sequence, not a peak, and this is the only type where the
	 * design says so outright.</b> Walking from the plate going under toward the plate
	 * riding over you cross a foreland basin, foothills, middle mountains, the wall, and
	 * a high plateau behind it. Five kinds of ground and about seven biomes out of one
	 * tectonic setting, in a fixed order, because that is the order a collision makes
	 * them in.
	 *
	 * <p>It was a single symmetric dome until now, which could express exactly one of
	 * the five. The frame for the rest has existed since relief started reading a signed
	 * coordinate; what was missing was an orientation, since both halves of a collision
	 * are continental and there is no crust type to read.
	 * {@link PlateSample#underthrustSign()} supplies it from the relative motion the
	 * plate map already hashes.
	 *
	 * <p>Assembled from humps that each reach zero, so continuity is a property of the
	 * parts rather than something to verify in the sum. The middle mountains are not a
	 * term: they are the front flank of the wall, which is what middle mountains are.
	 *
	 * <p><b>The plateau is not here, and was taken out after being built.</b> It sat
	 * from 1,100 to 2,400 blocks behind the crest, and walking across a real collision
	 * showed the margin's own weight falling from 1.000 at the crest to 0.206 at 537
	 * blocks behind it and to nothing by 1,200. Behind a range the ground belongs to the
	 * other edges of the cell the walker has entered, so a plateau hanging off this edge
	 * was cut off before it began. Tibet is the size of a plate interior and cannot live
	 * on one edge of a 6,000-block cell. It belongs to the crust cells on the riding-over
	 * side, as raised ground the whole cell stands on, and is its own slice.
	 *
	 * <p><b>The foreland basin is a downwarp, not a plain, and that is honest rather
	 * than incomplete.</b> The design calls this zone deposition, and deposition does
	 * not exist yet. But the tectonic half of it does: the crust really is bent below
	 * the surrounding plain by the weight of the range beside it, and that flexure is
	 * what this builds. Filling it flat is the deposition slice's job. Until then the
	 * drop is kept modest, because an unfilled foreland at the real flexural depth would
	 * read as a canyon in front of the range, the opposite of what it should be.
	 *
	 * @param toward signed distance from the margin, negative into the plate going
	 *               under and positive into the plate riding over
	 */
	private double collisionProfile(final double toward) {
		return wall(toward) + foothills(toward)
				- settings.collisionForelandDrop()
						* bump(toward, FORELAND_CENTRE, FORELAND_WIDTH);
	}

	private double wall(final double toward) {
		return settings.continentalCollisionRise() * bump(toward, 0.0, WALL_WIDTH);
	}

	private double foothills(final double toward) {
		return settings.collisionFoothillRise() * bump(toward, FOOTHILL_CENTRE, FOOTHILL_WIDTH);
	}

	/**
	 * A trench at the contact and a wall rising behind it, in one expression.
	 *
	 * @param landward signed distance from the margin, negative out to sea
	 */
	private double arcProfile(
			final double landward, final double arcRise, final double trenchDrop) {
		return trenchDrop * bump(landward, TRENCH_CENTRE, TRENCH_WIDTH)
				+ arcRise * bump(landward, ARC_CENTRE, ARC_WIDTH);
	}

	/**
	 * A dropped floor between two raised shoulders.
	 *
	 * <p>Symmetric, so orientation does not arise. The shape is the point: a rift is
	 * the one margin where the ground at the boundary is lower than the ground on
	 * either side of it, and no single peak height can say that. The shoulders are
	 * what make the East African Rift and the Dead Sea read as rifts rather than as
	 * dents.
	 */
	private double riftProfile(final double across) {
		double magnitude = Math.abs(across);

		return settings.continentalRiftDrop() * bump(magnitude, 0.0, RIFT_FLOOR_WIDTH)
				+ settings.riftShoulderRise() * bump(magnitude, RIFT_SHOULDER_CENTRE, RIFT_SHOULDER_WIDTH);
	}

	/**
	 * A train of tilted blocks on a subsided province: Basin and Range.
	 *
	 * <p><b>The only profile here that repeats, and repeating is the whole idea.</b>
	 * Every other range type is a hump, or a sum of humps, that rises once and falls
	 * once. Where extension is spread over a province rather than concentrated on one
	 * line, the crust breaks into many blocks and the same landform happens over and
	 * over across the range. Expressed as a periodic function of the signed across-axis
	 * it costs no more than the humps do.
	 *
	 * <p>Two terms. The subsidence is a plain dome, so the province is a broad shallow
	 * bowl: thinned crust sits lower, and without it the basins between blocks would be
	 * open troughs running out of the province at both ends rather than closed ones.
	 * The blocks ride on top of it. Both are multiplied by the same envelope, so the
	 * entire landform fades out at the edge of the margin's reach and the last block
	 * before that edge is a small one rather than a cliff.
	 */
	private double faultBlockProfile(final double across, final double alongBoundary) {
		double envelope = dome(Math.abs(across));

		if (envelope <= 0.0) {
			return 0.0;
		}

		// Phase read in the margin's own frame, so both sides of the province see the
		// same train. Sampling it in world coordinates would be equally continuous but
		// would not turn with the margin, and a set of blocks running at an angle to
		// the range they belong to is worse than a set running perfectly straight.
		double phase = faultPhase.sample(alongBoundary, across * FAULT_PHASE_SKEW)
				* FAULT_PHASE_JITTER;

		double cycle = across / faultBlockSpacingBlocks + phase;

		return envelope * (settings.faultBlockRise() * halfGraben(cycle - Math.floor(cycle))
				- settings.faultBlockSubsidence());
	}

	/**
	 * One tilted block, as a fraction of its height, over one cycle in {@code [0, 1)}.
	 *
	 * <p>Flat floor, then a steep scarp, then a long gentle dip slope back down. That
	 * order is what makes it a half graben rather than a row of hills: the block is a
	 * slab of crust hinged along one edge and dropped along the other, so the fault
	 * face is short and steep and the top of the slab is a ramp. At the default shares
	 * the scarp climbs about three and a half times as steeply as the dip slope
	 * descends, and every range in the province leans the same way, which is the thing
	 * you notice from the air.
	 *
	 * <p>Assembled from smoothsteps, whose derivative vanishes at both ends, so the
	 * floor meets the scarp and the scarp meets the dip slope without a crease and the
	 * end of one cycle meets the start of the next at zero. The crest is the only sharp
	 * feature and it is sharp by construction, not by accident.
	 */
	private static double halfGraben(final double t) {
		if (t < FAULT_FLOOR_SHARE) {
			return 0.0;
		}

		if (t < FAULT_FLOOR_SHARE + FAULT_SCARP_SHARE) {
			return smoothstep((t - FAULT_FLOOR_SHARE) / FAULT_SCARP_SHARE);
		}

		double dipShare = 1.0 - FAULT_FLOOR_SHARE - FAULT_SCARP_SHARE;

		return 1.0 - smoothstep((t - FAULT_FLOOR_SHARE - FAULT_SCARP_SHARE) / dipShare);
	}

	/**
	 * A smooth hump centred somewhere along the across-axis.
	 *
	 * <p>Centre and width are fractions of the range half-width, so every profile
	 * rescales with the range rather than needing its own absolute distances.
	 */
	private double bump(final double across, final double centre, final double width) {
		return domeAt(
				Math.abs(across - centre * rangeWidthBlocks), width * rangeWidthBlocks);
	}

	/** The standard hump, one range half-width wide. */
	private double dome(final double distance) {
		return domeAt(distance, rangeWidthBlocks);
	}

	/**
	 * How far this type of range reaches.
	 *
	 * <p>Used for the profile and for the blend weight alike, and it has to be both.
	 * A margin that stopped building at one distance while still claiming influence
	 * out to another would take a share of the blend from its neighbours across
	 * ground it does nothing to.
	 */
	public double reach(final RangeType type) {
		return type == RangeType.FOSSIL_SUTURE
				? rangeWidthBlocks * SUTURE_WIDTH_FACTOR
				: rangeWidthBlocks;
	}

	/**
	 * How much of a fossil suture is left, in {@code [0, 1]}.
	 *
	 * <p>Three factors, and the first two are what stop sutures from being everywhere.
	 *
	 * <p><b>Continental crust only.</b> Ocean floor is young and recycled; it has no
	 * finished collisions in it because nothing that old survives there. Without this
	 * test every ocean basin in the world was lifted, and land went from 33.9 percent
	 * of the map to 60.2.
	 *
	 * <p><b>A belt, not a lottery per seam.</b> Sutures are linear because they trace
	 * one collision across a continent, so the decision is read from a low-frequency
	 * field at the margin's own midpoint rather than hashed per seam. Adjacent seams
	 * then agree, and what appears is a band of worn ridges running for tens of
	 * thousands of blocks with quiet ground either side. Hashing each seam
	 * independently gives isolated fragments and, with 6,000-block cells, corrugates
	 * an entire continent: measured as roughly 50 blocks of relief added to the far
	 * bins of every other range type in the world.
	 *
	 * <p><b>Then age.</b> Drawn toward the old end, so even inside a belt the seams
	 * vary from a respectable range down to nothing.
	 *
	 * <p>Scales influence as well as height, so a suture worn to nothing has no say in
	 * what its neighbours look like.
	 */
	private double survival(final PlateSample sample) {
		if (!sample.lowCrust().isContinental() || !sample.highCrust().isContinental()) {
			return 0.0;
		}

		// The belt decides where, and saturates. Letting its value scale the height
		// as well made every suture a fraction of one: the field rarely runs far past
		// its own threshold, so the tallest suture in the world reached y=118 against
		// a setting of 300. Age is what decides how much survives.
		double belt = smoothstep(
				(beltAt(sutureBelt, sample) - SUTURE_BELT_THRESHOLD) / SUTURE_BELT_SOFTNESS);

		if (belt <= 0.0) {
			return 0.0;
		}

		double age = Hashing.unitDouble(
				sample.marginId(), sample.lowCrust().cellX(), sample.lowCrust().cellZ(),
				SALT_SUTURE_AGE);

		return belt * Math.pow(1.0 - age, SUTURE_AGE_FALLOFF);
	}

	/**
	 * Smooth hump of a given width, reaching zero at its edge.
	 *
	 * <p>Uses the complement of smoothstep, whose derivative is zero at both ends. A
	 * linear falloff would leave a visible crease where a feature meets the plain,
	 * and a sharp peak at the centre would produce a razor edge rather than a crest.
	 *
	 * <p>The one shape every profile here is assembled from. Giving each range type
	 * its own curve would put the burden of continuity on each of them separately;
	 * summing humps that are each smooth and each reach zero means a profile cannot
	 * be discontinuous however the humps are arranged.
	 *
	 * <p>Package visible because {@link HotspotField} assembles its shields and swells
	 * from the same hump. A second copy of this curve there would be a second answer to
	 * the question of how relief reaches zero, and the probe layer already paid for
	 * learning what a second copy costs.
	 */
	private static double smoothstep(final double x) {
		double t = Math.max(0.0, Math.min(1.0, x));

		return t * t * (3.0 - 2.0 * t);
	}

	static double domeAt(final double distance, final double width) {
		if (distance >= width) {
			return 0.0;
		}

		double t = distance / width;

		return 1.0 - (t * t * (3.0 - 2.0 * t));
	}

}
