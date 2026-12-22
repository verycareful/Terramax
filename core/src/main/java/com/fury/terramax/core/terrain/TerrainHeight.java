package com.fury.terramax.core.terrain;

import com.fury.terramax.core.erosion.ErodedGround;
import com.fury.terramax.core.fluvial.DrainageMap;
import com.fury.terramax.core.fluvial.DrainageSample;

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
	private final UpliftHeight uplift;
	private final DrainageMap drainage;
	private final ErodedGround ground;

	public TerrainHeight(
			final UpliftHeight uplift, final DrainageMap drainage, final ErodedGround ground) {
		this.uplift = uplift;
		this.drainage = drainage;
		this.ground = ground;
	}

	@Override
	public double heightAt(final double worldX, final double worldZ) {
		return ground.heightAt(worldX, worldZ);
	}

	/** The height here with everything that explains it. */
	public TerrainColumn columnAt(final double worldX, final double worldZ) {
		MarginWeights margins = new MarginWeights();
		UpliftHeight.Sample built = uplift.sample(worldX, worldZ, margins);
		DrainageSample drain = drainage.sample(worldX, worldZ, false);
		double surface = heightAt(worldX, worldZ);

		return new TerrainColumn(surface, waterLevel(surface, drain), built, margins);
	}

	/** A lake where the drainage left one, the sea where the ground is below it. */
	private double waterLevel(final double surface, final DrainageSample drain) {
		if (drain.underLake(surface)) {
			return drain.lakeSurface();
		}

		return surface < uplift.seaLevel() ? uplift.seaLevel() : TerrainColumn.NO_WATER;
	}
}
