// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.block;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.RedStoneOreBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** A block for each ore in each rock that holds it. */
public final class OreBlocks {
	/** How much harder an ore is than its rock, and how it stands up to blasts, as in vanilla. */
	private static final float EXTRA_HARDNESS = 1.5F;
	private static final float RESISTANCE = 3.0F;

	/** Light of redstone ore that has been touched, as in vanilla. */
	private static final int REDSTONE_LIGHT = 9;

	public static final List<OreBlock> ALL = Arrays.stream(Ore.values())
			.flatMap(ore -> ore.rocks().stream().map(rock -> new OreBlock(ore, rock, register(ore, rock))))
			.toList();

	private OreBlocks() {
	}

	/** An ore in one kind of rock. */
	public record OreBlock(Ore ore, Block rock, Block block) {
	}

	/** Loading this class registers the blocks. */
	static void register() {
	}

	/** The blocks of an ore, one for each rock it is found in. */
	public static List<Block> of(final Ore ore) {
		return ALL.stream().filter(entry -> entry.ore() == ore).map(OreBlock::block).toList();
	}

	/** The block of an ore in a rock, or empty where that rock never holds it. */
	public static Optional<Block> of(final Ore ore, final Block rock) {
		return ALL.stream().filter(entry -> entry.ore() == ore && entry.rock() == rock)
				.map(OreBlock::block).findFirst();
	}

	private static Block register(final Ore ore, final Block rock) {
		String name = BuiltInRegistries.BLOCK.getKey(rock).getPath() + "_" + ore.id() + "_ore";
		BlockBehaviour.Properties properties = BlockBehaviour.Properties.ofFullCopy(rock)
				.strength(rock.defaultDestroyTime() + EXTRA_HARDNESS, RESISTANCE);

		if (ore == Ore.REDSTONE) {
			return TerramaxBlocks.register(name, RedStoneOreBlock::new, properties.randomTicks()
					.lightLevel(state -> state.getValue(RedStoneOreBlock.LIT) ? REDSTONE_LIGHT : 0));
		}

		return TerramaxBlocks.register(name,
				all -> new DropExperienceBlock(ore.experience(), all), properties);
	}
}
