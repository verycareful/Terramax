package com.fury.terramax.worldgen;

import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.terrain.RangeType;

import java.util.Set;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The block each rock is shown as. */
public final class RockBlocks {
	/** What the ground is filled with before its rocks are known. */
	public static final BlockState FILL = Blocks.STONE.defaultBlockState();

	private static final BlockState ANDESITE = Blocks.ANDESITE.defaultBlockState();
	private static final BlockState DIORITE = Blocks.DIORITE.defaultBlockState();
	private static final BlockState SANDSTONE = Blocks.SANDSTONE.defaultBlockState();
	private static final BlockState STONE = Blocks.STONE.defaultBlockState();
	private static final BlockState TUFF = Blocks.TUFF.defaultBlockState();

	private static final Set<Block> ALL = Set.of(
			Blocks.ANDESITE, Blocks.DIORITE, Blocks.SANDSTONE, Blocks.STONE, Blocks.TUFF);

	private RockBlocks() {
	}

	/**
	 * @param landform what built the ground here. Sandstone is yellow only in rifts: in layered
	 *                 peaks its beds would stand out as stripes
	 */
	public static BlockState of(final Rock rock, final RangeType landform) {
		return switch (rock) {
			case LIMESTONE, SCHIST, LAVA -> ANDESITE;
			case SHALE, ASH -> TUFF;
			case GNEISS -> STONE;
			// Vanilla's granite is pink, which looks like paint on a large face.
			case GRANITE -> DIORITE;
			case SANDSTONE -> landform == RangeType.CONTINENTAL_RIFT ? SANDSTONE : STONE;
		};
	}

	/** True for a block that some rock is shown as, so not for ores or anything built. */
	public static boolean isRock(final BlockState state) {
		return ALL.contains(state.getBlock());
	}
}
