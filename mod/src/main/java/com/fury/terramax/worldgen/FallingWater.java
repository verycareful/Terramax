package com.fury.terramax.worldgen;

import com.fury.terramax.core.terrain.TerrainColumn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Sets water flowing where a river steps down.
 *
 * <p>The game leaves the water of a new chunk standing until something beside it changes, so a
 * fall would be a still wall.
 */
public final class FallingWater {
	private FallingWater() {
	}

	/**
	 * Marks the water at the top of each step, for the game to move once the chunk is finished.
	 *
	 * <p>The top is enough: what runs over the edge falls all the way down.
	 */
	public static void mark(final ChunkAccess chunk, final TerrainColumns columns) {
		ChunkPos chunkPos = chunk.getPos();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int z = 0; z < SectionPos.SECTION_SIZE; z++) {
			for (int x = 0; x < SectionPos.SECTION_SIZE; x++) {
				pos.set(chunkPos.getBlockX(x), 0, chunkPos.getBlockZ(z));
				TerrainColumn column = columns.at(pos.getX(), pos.getZ());

				// Water at the sea's level or below it has nowhere to fall.
				if (column.waterLevel() <= 0.0) {
					continue;
				}

				pos.setY(TerrainColumns.topWaterBlockOf(column));

				if (chunk.getBlockState(pos).is(Blocks.WATER) && isEdge(chunkPos, pos, columns)) {
					chunk.markPosForPostProcessing(pos);
				}
			}
		}
	}

	/** Whether a column beside this water ends below it. */
	private static boolean isEdge(final ChunkPos chunkPos, final BlockPos water, final TerrainColumns columns) {
		for (Direction side : Direction.Plane.HORIZONTAL) {
			int x = water.getX() + side.getStepX();
			int z = water.getZ() + side.getStepZ();
			TerrainColumn beside = chunkPos.equals(ChunkPos.containing(new BlockPos(x, 0, z)))
					? columns.at(x, z)
					// Not remembered: it would push out a column of this chunk.
					: columns.world().terrain().columnAt(x, z);

			if (Math.max(TerrainColumns.topBlockOf(beside.surface()),
					TerrainColumns.topWaterBlockOf(beside)) < water.getY()) {
				return true;
			}
		}

		return false;
	}
}
