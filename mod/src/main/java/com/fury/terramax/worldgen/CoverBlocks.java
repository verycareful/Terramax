package com.fury.terramax.worldgen;

import com.fury.terramax.core.erosion.Cover;
import com.fury.terramax.core.erosion.GroundCover;

import java.util.Set;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import org.jspecify.annotations.Nullable;

/** The blocks each cover is shown as. */
public final class CoverBlocks {
	private static final BlockState CLAY = Blocks.CLAY.defaultBlockState();
	private static final BlockState COARSE_DIRT = Blocks.COARSE_DIRT.defaultBlockState();
	/** Stands in for a gravel the colour of the sand around it. */
	private static final BlockState DESERT_GRAVEL =
			Blocks.DYED_TERRACOTTA.pick(DyeColor.WHITE).defaultBlockState();
	private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
	private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
	private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
	private static final BlockState MUD = Blocks.MUD.defaultBlockState();
	private static final BlockState SAND = Blocks.SAND.defaultBlockState();
	private static final BlockState SANDSTONE = Blocks.SANDSTONE.defaultBlockState();

	/** Sandstone is left out: it is also a rock. */
	private static final Set<Block> ALL = Set.of(
			Blocks.CLAY, Blocks.COARSE_DIRT, DESERT_GRAVEL.getBlock(), Blocks.DIRT,
			Blocks.GRASS_BLOCK, Blocks.GRAVEL, Blocks.MUD, Blocks.SAND);

	private CoverBlocks() {
	}

	/**
	 * The block at a depth, or null where the rock shows.
	 *
	 * @param under blocks between it and the top of the ground. Negative where a structure has
	 *              raised the ground, which it does with more of the same
	 */
	public static @Nullable BlockState at(final GroundCover cover, final int under) {
		long thickness = Math.round(cover.depth());

		if (cover.cover() == Cover.NONE || under >= thickness + Math.round(cover.hardened())) {
			return null;
		}

		return under >= thickness ? SANDSTONE : loose(cover.cover(), under <= 0);
	}

	private static BlockState loose(final Cover cover, final boolean top) {
		return switch (cover) {
			case GRASS -> top ? GRASS : DIRT;
			case BARE_SOIL -> top ? COARSE_DIRT : DIRT;
			case SAND -> SAND;
			case GRAVEL -> GRAVEL;
			case DESERT_GRAVEL -> DESERT_GRAVEL;
			case MUD -> MUD;
			case CLAY -> CLAY;
			case NONE -> throw new IllegalArgumentException("Bare rock has no cover");
		};
	}

	/** True for a block that some loose cover is shown as. */
	public static boolean isLoose(final BlockState state) {
		return ALL.contains(state.getBlock());
	}
}
