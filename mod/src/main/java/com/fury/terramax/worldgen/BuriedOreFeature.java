// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.mojang.serialization.MapCodec;

import java.util.function.Function;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.BlockReplacement;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.OreFeature;

/**
 * Vanilla's vein without the blocks that would show at the surface or on the bed of water, also in the
 * face of a cliff. Walls of caves may show it.
 */
public record BuriedOreFeature(OreFeature vein) implements Feature {
	public static final MapCodec<BuriedOreFeature> CODEC =
			OreFeature.CODEC.xmap(BuriedOreFeature::new, BuriedOreFeature::vein);

	@Override
	public MapCodec<BuriedOreFeature> codec() {
		return CODEC;
	}

	/** The vein asks about each block without its level, so each placement gets a vein that knows it. */
	@Override
	public boolean place(
			final WorldGenLevel level, final ChunkGenerator chunkGenerator,
			final RandomSource random, final BlockPos origin) {
		return new OreFeature(vein.targetStates(), vein.size(), vein.discardChanceOnAirExposure()) {
			@Override
			public boolean canPlaceOre(
					final BlockState state, final Function<BlockPos, BlockState> blockGetter,
					final RandomSource random, final BlockReplacement target,
					final BlockPos.MutableBlockPos pos) {
				return super.canPlaceOre(state, blockGetter, random, target, pos) && isBuried(level, pos);
			}
		}.place(level, chunkGenerator, random, origin);
	}

	/** True where neither the top nor a side of the block is open to the sky or to water under it. */
	private static boolean isBuried(final WorldGenLevel level, final BlockPos pos) {
		if (pos.getY() + 1 >= groundTop(level, pos.getX(), pos.getZ())) {
			return false;
		}

		for (Direction side : Direction.Plane.HORIZONTAL) {
			if (pos.getY() >= groundTop(level, pos.getX() + side.getStepX(), pos.getZ() + side.getStepZ())) {
				return false;
			}
		}

		return true;
	}

	/** One above the highest solid block. */
	private static int groundTop(final WorldGenLevel level, final int blockX, final int blockZ) {
		return level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, blockX, blockZ);
	}
}
