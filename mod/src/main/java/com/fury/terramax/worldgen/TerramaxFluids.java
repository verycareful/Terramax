package com.fury.terramax.worldgen;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Aquifer;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/** What fills the open space of a Terramax world: the sea, and lava at the very bottom. */
public final class TerramaxFluids {
	/**
	 * Lava fills open space below this height, and water from here up to the sea.
	 *
	 * <p>Vanilla draws the line at -54. Between a quarter and a third of the sea floor here
	 * lies deeper than that, and would be covered in lava.
	 */
	private static final int LAVA_LEVEL = -236;

	private TerramaxFluids() {
	}

	public static Aquifer.FluidPicker picker(final NoiseGeneratorSettings settings) {
		Aquifer.FluidStatus lava =
				new Aquifer.FluidStatus(LAVA_LEVEL, Blocks.LAVA.defaultBlockState());
		Aquifer.FluidStatus sea =
				new Aquifer.FluidStatus(settings.seaLevel(), settings.defaultFluid());

		return (blockX, blockY, blockZ) -> blockY < LAVA_LEVEL ? lava : sea;
	}
}
