// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.block.TerramaxBlocks;
import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.geology.SandstoneKind;

import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/** The block each rock is shown as. */
public final class RockBlocks {
	/** What the ground is filled with before its rocks are known. */
	public static final BlockState FILL = Blocks.STONE.defaultBlockState();

	private static final BlockState ASH = TerramaxBlocks.ASH_STONE.defaultBlockState();
	private static final BlockState GNEISS = TerramaxBlocks.GNEISS.defaultBlockState();
	private static final BlockState GRANITE = TerramaxBlocks.GRANITE.defaultBlockState();
	private static final BlockState LAVA = TerramaxBlocks.FLOW_BASALT.defaultBlockState();
	private static final BlockState LIMESTONE = TerramaxBlocks.LIMESTONE.defaultBlockState();
	private static final BlockState SCHIST = TerramaxBlocks.SCHIST.defaultBlockState();
	private static final BlockState SHALE = TerramaxBlocks.SHALE.defaultBlockState();
	private static final BlockState SANDSTONE = TerramaxBlocks.SANDSTONE.defaultBlockState();
	private static final BlockState MOUNTAIN_SANDSTONE = TerramaxBlocks.MOUNTAIN_SANDSTONE.defaultBlockState();
	private static final BlockState RIFT_SANDSTONE = TerramaxBlocks.RIFT_SANDSTONE.defaultBlockState();

	private RockBlocks() {
	}

	/** @param sandstone how sandstone looks here. The other rocks look the same everywhere */
	public static BlockState of(final Rock rock, final SandstoneKind sandstone) {
		return switch (rock) {
			case ASH -> ASH;
			case GNEISS -> GNEISS;
			case GRANITE -> GRANITE;
			case LAVA -> LAVA;
			case LIMESTONE -> LIMESTONE;
			case SCHIST -> SCHIST;
			case SHALE -> SHALE;
			case SANDSTONE -> switch (sandstone) {
				case LOWLAND -> SANDSTONE;
				case MOUNTAIN -> MOUNTAIN_SANDSTONE;
				case RIFT -> RIFT_SANDSTONE;
			};
		};
	}

	/**
	 * True for a block that some rock is shown as, so not for ores or anything built. The fill
	 * counts, since any that is left is ground whose rock was never laid.
	 */
	public static boolean isRock(final BlockState state) {
		return state == FILL || TerramaxBlocks.ROCKS.contains(state.getBlock());
	}
}
