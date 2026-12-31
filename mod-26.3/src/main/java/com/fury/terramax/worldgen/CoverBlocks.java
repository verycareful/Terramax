// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.block.TerramaxBlocks;
import com.fury.terramax.core.erosion.Cover;
import com.fury.terramax.core.erosion.Frost;
import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.world.DimensionBounds;

import java.util.Set;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SnowyBlock;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/** The blocks each cover is shown as. */
public final class CoverBlocks {
	/** The ice on frozen water. */
	public static final BlockState FROZEN_WATER = Blocks.ICE.defaultBlockState();

	private static final BlockState CLAY = Blocks.CLAY.defaultBlockState();
	private static final BlockState COARSE_DIRT = Blocks.COARSE_DIRT.defaultBlockState();
	private static final BlockState DESERT_GRAVEL = TerramaxBlocks.DESERT_GRAVEL.defaultBlockState();
	private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
	private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
	private static final BlockState GULLY_ICE = Blocks.PACKED_ICE.defaultBlockState();
	private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
	private static final BlockState MUD = Blocks.MUD.defaultBlockState();
	private static final BlockState POWDER_SNOW = Blocks.POWDER_SNOW.defaultBlockState();
	private static final BlockState SAND = Blocks.SAND.defaultBlockState();
	private static final BlockState SANDSTONE = Blocks.SANDSTONE.defaultBlockState();

	private static final BlockState SNOW = Blocks.SNOW_BLOCK.defaultBlockState();
	private static final BlockState SNOWY_GRASS = GRASS.setValue(SnowyBlock.SNOWY, true);

	/** Layers in a full block of snow, and the most laid on top of one. */
	private static final int FULL_LAYERS = SnowLayerBlock.MAX_HEIGHT;
	private static final int MOST_LAYERS = FULL_LAYERS - 1;

	private static final Set<Block> ALL = Set.of(
			Blocks.CLAY, Blocks.COARSE_DIRT, DESERT_GRAVEL.getBlock(), Blocks.DIRT,
			Blocks.GRASS_BLOCK, Blocks.GRAVEL, Blocks.MUD, Blocks.PACKED_ICE, Blocks.POWDER_SNOW,
			Blocks.SAND, Blocks.SANDSTONE, Blocks.SNOW_BLOCK);

	private CoverBlocks() {
	}

	/**
	 * The block at a depth, or null where the rock shows.
	 *
	 * @param under blocks between it and the top of the ground. Negative where a structure has
	 *              raised the ground, which it does with more of the same
	 */
	public static @Nullable BlockState at(final GroundCover cover, final int under) {
		Frost frost = cover.frost();

		if (under < frozenBlocks(frost)) {
			return frozen(frost.kind());
		}

		long thickness = Math.round(cover.depth());

		if (cover.cover() == Cover.NONE || under >= thickness + Math.round(cover.hardened())) {
			return null;
		}

		return under >= thickness ? SANDSTONE : loose(cover, under <= 0);
	}

	/** Blocks of the ground that snow or ice takes the place of. */
	private static long frozenBlocks(final Frost frost) {
		return frost.kind() == Frost.Kind.FROZEN_WATER || isDusting(frost)
				? Integer.MIN_VALUE : Math.round(frost.depth());
	}

	/** Whether there is too little to fill a block, so that it only lies on the ground. */
	private static boolean isDusting(final Frost frost) {
		return frost.depth() < 1.0;
	}

	private static BlockState frozen(final Frost.Kind kind) {
		return switch (kind) {
			case SNOW -> SNOW;
			case POWDER_SNOW -> POWDER_SNOW;
			case GULLY_ICE -> GULLY_ICE;
			case NONE, FROZEN_WATER -> throw new IllegalArgumentException("Fills no ground: " + kind);
		};
	}

	/**
	 * The thin snow on top of the ground, or null for none.
	 *
	 * <p>It makes up for the ground being cut into whole blocks, so that gentle slopes of snow
	 * rise by layers, and it thins out toward the edge of the snow.
	 *
	 * @param surface height of the ground above the sea, before it is cut into blocks
	 */
	public static @Nullable BlockState layersOn(final GroundCover cover, final double surface) {
		Frost frost = cover.frost();

		if (frost.kind() != Frost.Kind.SNOW) {
			return null;
		}

		double blockTop = TerrainColumns.topBlockOf(surface) + 1 - DimensionBounds.SEA_LEVEL;
		double missing = surface + TerrainColumns.BLOCK_CENTRE - blockTop;
		int layers = (int) Math.min(MOST_LAYERS,
				Math.round(FULL_LAYERS * missing * Math.min(1.0, frost.depth())));

		if (isDusting(frost)) {
			layers = Math.max(1, layers);
		}

		return layers == 0 ? null
				: Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, layers);
	}

	private static BlockState loose(final GroundCover cover, final boolean top) {
		return switch (cover.cover()) {
			case GRASS -> !top ? DIRT : cover.frost().kind() == Frost.Kind.SNOW ? SNOWY_GRASS : GRASS;
			case BARE_SOIL -> top ? COARSE_DIRT : DIRT;
			case SAND -> SAND;
			case GRAVEL -> GRAVEL;
			case DESERT_GRAVEL -> DESERT_GRAVEL;
			case MUD -> MUD;
			case CLAY -> CLAY;
			case NONE -> throw new IllegalArgumentException("Bare rock has no cover");
		};
	}

	/** True for a block that some cover is shown as, hardened sand included. */
	public static boolean isLoose(final BlockState state) {
		return ALL.contains(state.getBlock());
	}
}
