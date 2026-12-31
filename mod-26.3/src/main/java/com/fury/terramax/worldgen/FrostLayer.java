// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.erosion.Frost;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.terrain.TerrainColumn;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;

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

	/**
	 * Takes the thin snow off a chunk. No tree grows through a layer of snow, so it has to be out of
	 * the way while plants are placed.
	 *
	 * @return what lay on each column, for {@link #layAgain}
	 */
	public static List<Lifted> lift(final ChunkAccess chunk) {
		List<Lifted> lifted = new ArrayList<>();
		ChunkPos chunkPos = chunk.getPos();

		for (int z = 0; z < SectionPos.SECTION_SIZE; z++) {
			for (int x = 0; x < SectionPos.SECTION_SIZE; x++) {
				BlockPos pos = new BlockPos(chunkPos.getBlockX(x),
						chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x, z), chunkPos.getBlockZ(z));
				BlockState top = chunk.getBlockState(pos);

				if (top.is(Blocks.SNOW)) {
					lifted.add(new Lifted(pos, top));
					chunk.setBlockState(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_NONE);
				}
			}
		}

		return lifted;
	}

	/** Puts snow back where nothing has grown, and a thin layer on the leaves over it. */
	public static void layAgain(final ChunkAccess chunk, final List<Lifted> lifted) {
		for (Lifted snow : lifted) {
			BlockPos pos = snow.pos();

			if (chunk.getBlockState(pos).isAir() && !chunk.getBlockState(pos.below()).isAir()) {
				chunk.setBlockState(pos, snow.state(), Block.UPDATE_NONE);
			}

			BlockPos top = pos.atY(chunk.getHeight(Heightmap.Types.WORLD_SURFACE,
					SectionPos.sectionRelative(pos.getX()), SectionPos.sectionRelative(pos.getZ())));

			if (chunk.getBlockState(top).is(BlockTags.LEAVES)) {
				chunk.setBlockState(top.above(), Blocks.SNOW.defaultBlockState(), Block.UPDATE_NONE);
			}
		}
	}

	/** Snow taken off a column. */
	public record Lifted(BlockPos pos, BlockState state) {
	}
}
