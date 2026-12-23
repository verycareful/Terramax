package com.fury.terramax.worldgen;

import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.terrain.RangeType;

import java.util.List;

import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The block each rock is shown as.
 *
 * <p>Concrete stands in for rocks that have no block of their own, one colour for each, so that
 * no two rocks look alike and none passes for finished.
 */
public final class RockBlocks {
	/** What the ground is filled with before its rocks are known. */
	public static final BlockState FILL = Blocks.STONE.defaultBlockState();

	private static final BlockState ASH = concrete(DyeColor.BLACK);
	private static final BlockState GNEISS = concrete(DyeColor.CYAN);
	private static final BlockState GRANITE = concrete(DyeColor.PINK);
	private static final BlockState LAVA = concrete(DyeColor.BROWN);
	private static final BlockState LIMESTONE = concrete(DyeColor.LIGHT_GRAY);
	private static final BlockState SCHIST = concrete(DyeColor.GREEN);
	private static final BlockState SHALE = concrete(DyeColor.GRAY);
	private static final BlockState SANDSTONE = concrete(DyeColor.YELLOW);
	private static final BlockState RIFT_SANDSTONE = Blocks.SANDSTONE.defaultBlockState();

	/** Blocks that stand in for a rock. Ores must be able to replace them. */
	public static final List<Block> STAND_INS = List.of(
			ASH.getBlock(), GNEISS.getBlock(), GRANITE.getBlock(), LAVA.getBlock(),
			LIMESTONE.getBlock(), SCHIST.getBlock(), SHALE.getBlock(), SANDSTONE.getBlock());

	private RockBlocks() {
	}

	/** @param landform what built the ground here. Sandstone has its own block only in rifts */
	public static BlockState of(final Rock rock, final RangeType landform) {
		return switch (rock) {
			case ASH -> ASH;
			case GNEISS -> GNEISS;
			case GRANITE -> GRANITE;
			case LAVA -> LAVA;
			case LIMESTONE -> LIMESTONE;
			case SCHIST -> SCHIST;
			case SHALE -> SHALE;
			case SANDSTONE -> landform == RangeType.CONTINENTAL_RIFT ? RIFT_SANDSTONE : SANDSTONE;
		};
	}

	/**
	 * True for a block that some rock is shown as, so not for ores or anything built. The fill
	 * counts, since any that is left is ground whose rock was never laid.
	 */
	public static boolean isRock(final BlockState state) {
		return state == FILL || state == RIFT_SANDSTONE || STAND_INS.contains(state.getBlock());
	}

	private static BlockState concrete(final DyeColor colour) {
		return Blocks.CONCRETE.pick(colour).defaultBlockState();
	}
}
