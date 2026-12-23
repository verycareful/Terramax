package com.fury.terramax.worldgen;

import com.fury.terramax.core.erosion.Frost;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.terrain.TerrainColumn;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/**
 * Lays what material rules cannot, since they only replace solid blocks: thin snow on top of
 * the ground, and ice on water.
 */
public final class FrostLayer {
	private FrostLayer() {
	}

	/** Lays both over a chunk whose cover is in place. */
	public static void lay(final ChunkAccess chunk, final TerrainColumns columns) {
		ChunkPos chunkPos = chunk.getPos();
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

		for (int z = 0; z < SectionPos.SECTION_SIZE; z++) {
			for (int x = 0; x < SectionPos.SECTION_SIZE; x++) {
				pos.set(chunkPos.getBlockX(x), 0, chunkPos.getBlockZ(z));
				layColumn(chunk, pos, columns.at(pos.getX(), pos.getZ()),
						columns.coverAt(pos.getX(), pos.getZ()));
			}
		}
	}

	private static void layColumn(
			final ChunkAccess chunk, final BlockPos.MutableBlockPos pos,
			final TerrainColumn column, final GroundCover cover) {
		if (cover.frost().kind() == Frost.Kind.FROZEN_WATER) {
			pos.setY(TerrainColumns.topBlockOf(column.waterLevel()));

			if (chunk.getBlockState(pos).is(Blocks.WATER)) {
				chunk.setBlockState(pos, CoverBlocks.FROZEN_WATER, Block.UPDATE_NONE);
			}

			return;
		}

		BlockState snow = CoverBlocks.layersOn(cover, column.surface());

		// A structure may have dug the ground away here, or raised it.
		if (snow != null
				&& chunk.getBlockState(pos.setY(TerrainColumns.topBlockOf(column.surface()))).isSolid()
				&& chunk.getBlockState(pos.move(0, 1, 0)).isAir()) {
			chunk.setBlockState(pos, snow, Block.UPDATE_NONE);
		}
	}
}
