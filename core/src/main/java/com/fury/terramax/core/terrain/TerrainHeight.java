// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.terrain;

import com.fury.terramax.core.climate.LocalClimate;
import com.fury.terramax.core.erosion.CoverField;
import com.fury.terramax.core.erosion.ErodedGround;
import com.fury.terramax.core.erosion.ErodedWindow;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.erosion.LooseGround;
import com.fury.terramax.core.erosion.RockField;
import com.fury.terramax.core.erosion.Shore;
import com.fury.terramax.core.erosion.Traveller;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;
import com.fury.terramax.core.fluvial.RiverSample;
import com.fury.terramax.core.fluvial.RiversBeside;
import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.geology.SandstoneKind;
import com.fury.terramax.core.util.SolvedStore;
import java.util.Collection;
import java.util.OptionalDouble;
import java.util.function.DoubleFunction;

/**
 * The finished surface of a Terramax world, and the reasons for it.
 *
 * <p>The ground is {@link ErodedGround}: uplift raises it while rivers cut it. The drainage
 * network adds the standing water, and the uplift adds what built the place.
 *
 * <p>Pure function of position, as {@link HeightField} requires. No state, no ordering
 * dependency, so a chunk generated alone matches the same chunk generated in a batch.
 */
public final class TerrainHeight implements HeightField {
	/** Blocks between the places {@link #lowestWithin} reads. */
	private static final double LOWEST_STEP = 8.0;

	private final UpliftHeight uplift;
	private final DrainageMap drainage;
	private final ErodedGround ground;
	private final RockField rocks;
	private final CoverField covers;
	private final SandstoneField sandstones;
	private final CaveMouths mouths;

	public TerrainHeight(
			final long seed, final UpliftHeight uplift, final DrainageMap drainage, final ErodedGround ground,
			final RockField rocks, final CoverField covers) {
		this.uplift = uplift;
		this.drainage = drainage;
		this.ground = ground;
		this.rocks = rocks;
		this.covers = covers;
		this.sandstones = new SandstoneField(seed);
		this.mouths = new CaveMouths(seed);
	}

	@Override
	public double heightAt(final double worldX, final double worldZ) {
		return ground.heightAt(worldX, worldZ);
	}

	/** The lowest ground of a rectangle, read every few blocks and on its edges. Solves what it needs. */
	public double lowestWithin(final double minX, final double minZ, final double maxX, final double maxZ) {
		int stepsX = (int) Math.ceil((maxX - minX) / LOWEST_STEP);
		int stepsZ = (int) Math.ceil((maxZ - minZ) / LOWEST_STEP);
		double lowest = Double.POSITIVE_INFINITY;

		for (int i = 0; i <= stepsX; i++) {
			for (int j = 0; j <= stepsZ; j++) {
				lowest = Math.min(lowest, heightAt(
						Math.min(minX + i * LOWEST_STEP, maxX), Math.min(minZ + j * LOWEST_STEP, maxZ)));
			}
		}

		return lowest;
	}

	/** The height here if it can be read at once, or empty where it is yet to be solved. */
	public OptionalDouble heightIfSolved(final double worldX, final double worldZ) {
		return ground.heightIfSolved(worldX, worldZ);
	}

	/** Whether the ground here has been solved before. See {@link ErodedGround#isKept}. */
	public boolean isKept(final double worldX, final double worldZ) {
		return ground.isKept(worldX, worldZ);
	}

	/** Whether chunks of a square can be made without a solve. See {@link ErodedGround#isReady}. */
	public boolean isReady(final double worldX, final double worldZ, final double reach) {
		return ground.isReady(worldX, worldZ, reach);
	}

	/** Has the ground of a square solved and waits for it. See {@link ErodedGround#solveAround}. */
	public void solveAround(final double worldX, final double worldZ, final double reach) {
		ground.solveAround(worldX, worldZ, reach);
	}

	/** How many pieces of land a square needs. See {@link ErodedGround#windowsAround}. */
	public int windowsAround(final double worldX, final double worldZ, final double reach) {
		return ground.windowsAround(worldX, worldZ, reach);
	}

	/** Gets the ground ready where these travellers are heading. See {@link ErodedGround#prepareFor}. */
	public void prepareFor(final Collection<Traveller> travellers) {
		ground.prepareFor(travellers);
	}

	/** The world is being closed. See {@link ErodedGround#leave}. */
	public void leave() {
		ground.leave();
	}

	/** Keeps solved ground here. See {@link ErodedGround#keepIn}. */
	public void keepIn(final SolvedStore<ErodedWindow> store) {
		ground.keepIn(store);
	}

	/** The rivers and streams that lie in this ground beside a place. */
	public RiversBeside riversBeside(final double worldX, final double worldZ) {
		return ground.riversBeside(worldX, worldZ);
	}

	/** The soil and rubble lying on the rock here. */
	public LooseGround looseAt(final double worldX, final double worldZ) {
		return ground.looseAt(worldX, worldZ);
	}

	/** The rock under a place, for each height in blocks above the sea. */
	public DoubleFunction<Rock> rocksAt(final double worldX, final double worldZ) {
		return rocks.at(worldX, worldZ);
	}

	/**
	 * How sandstone looks here, whether or not there is any.
	 *
	 * @param column what {@link #columnAt} gave for this place
	 */
	public SandstoneKind sandstoneAt(
			final double worldX, final double worldZ, final TerrainColumn column) {
		return sandstones.at(worldX, worldZ, column.uplift().tectonic());
	}

	/**
	 * What lies on the rock here.
	 *
	 * @param column what {@link #columnAt} gave for this place
	 */
	public GroundCover coverAt(
			final double worldX, final double worldZ, final TerrainColumn column) {
		return covers.at(worldX, worldZ, ground, column.surface(), column.waterLevel(), column.river());
	}

	/**
	 * The kind of seashore a place on dry land belongs to.
	 *
	 * @param surface the height of the ground here
	 */
	public Shore shoreAt(final double worldX, final double worldZ, final double surface) {
		return covers.shoreAt(worldX, worldZ, ground, surface);
	}

	/** How high caves may reach here, in blocks above the sea: over the ground where they may open. */
	public double caveCeilingAt(final double worldX, final double worldZ) {
		return CaveCeiling.at(this, drainage, mouths, uplift.seaLevel(), worldX, worldZ);
	}

	/** The climate that the ground and its cover follow. */
	public LocalClimate climateAt(final double worldX, final double worldZ) {
		return rocks.climateAt(worldX, worldZ);
	}

	/** Blocks to the sea, up to 1,000, which stands for all greater distances. */
	public double inlandAt(final double worldX, final double worldZ) {
		return ground.inlandAt(worldX, worldZ);
	}

	/** Whether fresh snow stays at this height above the sea. Never waits for ground to be solved. */
	public boolean snowSettlesAt(final double worldX, final double worldZ, final double height) {
		return covers.snowSettlesAt(worldX, worldZ, height);
	}

	/** The height here with everything that explains it. */
	public TerrainColumn columnAt(final double worldX, final double worldZ) {
		MarginWeights margins = new MarginWeights();
		UpliftHeight.Sample built = uplift.sample(worldX, worldZ, margins);
		DrainageSample drain = drainage.sample(worldX, worldZ);
		RiverSample river = ground.riversBeside(worldX, worldZ).at(worldX, worldZ);
		double surface = heightAt(worldX, worldZ);

		return new TerrainColumn(
				surface,
				waterLevel(surface, drainage.lakeSurfaceAt(worldX, worldZ), river,
						drainage.isCutOff(worldX, worldZ)), drain, river, built, margins);
	}

	/**
	 * What the place would be without rivers and erosion. Needs no ground solved, so it can be
	 * asked about wide areas; the finished ground lies lower almost everywhere.
	 */
	public TerrainColumn unerodedColumnAt(final double worldX, final double worldZ) {
		MarginWeights margins = new MarginWeights();
		UpliftHeight.Sample built = uplift.sample(worldX, worldZ, margins);
		double surface = built.height();

		return new TerrainColumn(
				surface,
				waterLevel(surface, drainage.lakeSurfaceAt(worldX, worldZ), RiverSample.NONE,
						drainage.isCutOff(worldX, worldZ)),
				drainage.sample(worldX, worldZ), RiverSample.NONE, built, margins);
	}

	/**
	 * A river on its bed, a lake where the drainage left one, the sea where the ground is below it.
	 *
	 * @param cutOff whether the place lies in a closed basin that the sea does not get into
	 */
	private double waterLevel(
			final double surface, final double lake, final RiverSample river,
			final boolean cutOff) {
		if (river.onWater()) {
			double level = river.levelOver(surface);

			if (level > surface && (cutOff || level > uplift.seaLevel())) {
				return level;
			}
		}

		if (lake > surface) {
			return lake;
		}

		return surface < uplift.seaLevel() && !cutOff ? uplift.seaLevel() : TerrainColumn.NO_WATER;
	}
}
