// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;

/**
 * Places a feature throughout a chunk's ground from some height up to the surface, as densely in a
 * high mountain as in a low one. A count over a range of heights cannot: it would need the most tries
 * for the highest mountain, and spend them on air everywhere else.
 *
 * @param fromY   lowest height
 * @param spacing blocks of height for each time it is placed
 */
public record HighGroundPlacement(int fromY, int spacing) implements PlacementModifier {
	public static final MapCodec<HighGroundPlacement> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
			Codec.INT.fieldOf("from_y").forGetter(HighGroundPlacement::fromY),
			Codec.intRange(1, Integer.MAX_VALUE).fieldOf("spacing").forGetter(HighGroundPlacement::spacing))
			.apply(instance, HighGroundPlacement::new));

	@Override
	public void modify(
			final PlacementContext context, final RandomSource random,
			final BlockPos origin, final Consumer<BlockPos> output) {
		ChunkAccess chunk = context.getLevel().getChunk(origin);
		int top = chunk.getHighestSectionPosition() + SectionPos.SECTION_SIZE;

		for (int bottom = fromY; bottom < top; bottom += spacing) {
			int x = origin.getX() + random.nextInt(SectionPos.SECTION_SIZE);
			int y = bottom + random.nextInt(spacing);
			int z = origin.getZ() + random.nextInt(SectionPos.SECTION_SIZE);

			if (y < context.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z)) {
				output.accept(new BlockPos(x, y, z));
			}
		}
	}

	@Override
	public MapCodec<HighGroundPlacement> codec() {
		return CODEC;
	}
}
