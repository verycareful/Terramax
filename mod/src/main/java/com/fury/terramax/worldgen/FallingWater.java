// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.terrain.TerrainColumn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Sets water flowing where a river steps down, or freezes its open side.
 *
 * <p>The game leaves the water of a new chunk standing until something beside it changes, so a
 * fall would be a still wall.
 */
public final class FallingWater {
	private FallingWater() {
	}

	/** Finishes the steps of a chunk whose water has its ice. */
	public static void finish(final ChunkAccess chunk, final TerrainColumns columns) {
		ChunkPos chunkPos = chunk.getPos();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int z = 0; z < SectionPos.SECTION_SIZE; z++) {
			for (int x = 0; x < SectionPos.SECTION_SIZE; x++) {
				pos.set(chunkPos.getBlockX(x), 0, chunkPos.getBlockZ(z));
				TerrainColumn column = columns.at(pos.getX(), pos.getZ());

				// The sea has nowhere to fall. A river at its level may, into a basin below it.
				if (column.isDry() || column.waterLevel() == 0.0 && !column.river().onWater()) {
					continue;
				}

				pos.setY(TerrainColumns.topWaterBlockOf(column));

				BlockState top = chunk.getBlockState(pos);

				if (top == CoverBlocks.FROZEN_WATER) {
					freezeSide(chunk, pos, lowestBeside(chunkPos, pos, columns));
				} else if (top.is(Blocks.WATER) && lowestBeside(chunkPos, pos, columns) < pos.getY()) {
					// The top is enough: what runs over the edge falls all the way down.
					chunk.markPosForPostProcessing(pos);
				}
			}
		}
	}

	/** Turns the water under a column's ice to ice as far down as it stands open. */
	private static void freezeSide(
			final ChunkAccess chunk, final BlockPos.MutableBlockPos pos, final int lowestBeside) {
		while (pos.getY() - 1 > lowestBeside && chunk.getBlockState(pos.move(0, -1, 0)).is(Blocks.WATER)) {
			chunk.setBlockState(pos, CoverBlocks.FROZEN_WATER, Block.UPDATE_NONE);
		}
	}

	/** The highest block of ground or water in the lowest of the four columns beside this one. */
	private static int lowestBeside(final ChunkPos chunkPos, final BlockPos water, final TerrainColumns columns) {
		int lowest = Integer.MAX_VALUE;

		for (Direction side : Direction.Plane.HORIZONTAL) {
			int x = water.getX() + side.getStepX();
			int z = water.getZ() + side.getStepZ();
			TerrainColumn beside = chunkPos.equals(ChunkPos.containing(new BlockPos(x, 0, z)))
					? columns.at(x, z)
					// Not remembered: it would push out a column of this chunk.
					: columns.world().terrain().columnAt(x, z);

			lowest = Math.min(lowest, Math.max(TerrainColumns.topBlockOf(beside.surface()),
					TerrainColumns.topWaterBlockOf(beside)));
		}

		return lowest;
	}
}
