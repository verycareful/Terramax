// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.terrain.Landform;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

/**
 * Places a feature at a random depth under the ground of a folded range, and nowhere else.
 *
 * @param maxDepth most blocks under the surface
 */
public record FoldedRangePlacement(int maxDepth) implements PlacementModifier {
	public static final MapCodec<FoldedRangePlacement> CODEC = Codec.intRange(1, Integer.MAX_VALUE)
			.fieldOf("max_depth").xmap(FoldedRangePlacement::new, FoldedRangePlacement::maxDepth);

	@Override
	public void modify(
			final PlacementContext context, final RandomSource random,
			final BlockPos origin, final Consumer<BlockPos> output) {
		boolean folded = TerrainColumns.of(context.getLevel().getLevel())
				.map(columns -> Landform.of(columns.at(origin.getX(), origin.getZ()).uplift()).isFolded())
				.orElse(false);

		if (folded) {
			int top = context.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, origin.getX(), origin.getZ());
			output.accept(origin.atY(top - 1 - random.nextInt(maxDepth)));
		}
	}

	@Override
	public MapCodec<FoldedRangePlacement> codec() {
		return CODEC;
	}
}
