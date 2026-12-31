// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.block;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/** Vanilla's ores, and which of Terramax's rocks each is found in. */
public enum Ore {
	COAL(Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE, UniformInt.of(0, 2), List.of(
			TerramaxBlocks.LIMESTONE, TerramaxBlocks.SANDSTONE, TerramaxBlocks.MOUNTAIN_SANDSTONE,
			TerramaxBlocks.SHALE)),
	IRON(Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE, ConstantInt.of(0), List.of(
			TerramaxBlocks.LIMESTONE, TerramaxBlocks.SANDSTONE, TerramaxBlocks.MOUNTAIN_SANDSTONE,
			TerramaxBlocks.RIFT_SANDSTONE, TerramaxBlocks.SHALE, TerramaxBlocks.GNEISS,
			TerramaxBlocks.SCHIST, TerramaxBlocks.GRANITE, TerramaxBlocks.FLOW_BASALT)),
	COPPER(Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE, ConstantInt.of(0), List.of(
			TerramaxBlocks.LIMESTONE, TerramaxBlocks.RIFT_SANDSTONE, TerramaxBlocks.SHALE,
			TerramaxBlocks.GRANITE, TerramaxBlocks.FLOW_BASALT)),
	GOLD(Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, ConstantInt.of(0), List.of(
			TerramaxBlocks.LIMESTONE, TerramaxBlocks.GNEISS, TerramaxBlocks.SCHIST, TerramaxBlocks.GRANITE,
			TerramaxBlocks.ASH_STONE)),
	/** Its block gives its experience by itself. */
	REDSTONE(Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE, ConstantInt.of(0), List.of(
			TerramaxBlocks.LIMESTONE, TerramaxBlocks.RIFT_SANDSTONE, TerramaxBlocks.GNEISS,
			TerramaxBlocks.GRANITE, TerramaxBlocks.FLOW_BASALT, TerramaxBlocks.ASH_STONE)),
	LAPIS(Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE, UniformInt.of(2, 5), List.of(
			TerramaxBlocks.LIMESTONE, TerramaxBlocks.GNEISS)),
	DIAMOND(Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE, UniformInt.of(3, 7), List.of(
			TerramaxBlocks.LIMESTONE, TerramaxBlocks.GNEISS, TerramaxBlocks.SCHIST,
			TerramaxBlocks.GRANITE)),
	EMERALD(Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE, UniformInt.of(3, 7), List.of(
			TerramaxBlocks.SCHIST, TerramaxBlocks.GRANITE)),
	/** Vanilla's lies in the Nether alone. */
	QUARTZ(UniformInt.of(2, 5), List.of(
			TerramaxBlocks.GNEISS, TerramaxBlocks.SCHIST, TerramaxBlocks.GRANITE));

	private final Optional<Block> inStone;
	private final Optional<Block> inDeepslate;
	private final IntProvider experience;
	private final List<Block> rocks;

	Ore(final Block inStone, final Block inDeepslate, final IntProvider experience, final List<Block> rocks) {
		this(Optional.of(inStone), Optional.of(inDeepslate), experience, rocks);
	}

	Ore(final IntProvider experience, final List<Block> rocks) {
		this(Optional.empty(), Optional.empty(), experience, rocks);
	}

	Ore(
			final Optional<Block> inStone, final Optional<Block> inDeepslate,
			final IntProvider experience, final List<Block> rocks) {
		this.inStone = inStone;
		this.inDeepslate = inDeepslate;
		this.experience = experience;
		this.rocks = rocks;
	}

	public String id() {
		return name().toLowerCase(Locale.ROOT);
	}

	/** Vanilla's block of this ore in stone, or empty where it has none. */
	public Optional<Block> inStone() {
		return inStone;
	}

	/** Vanilla's block of this ore in deepslate, or empty where it has none. */
	public Optional<Block> inDeepslate() {
		return inDeepslate;
	}

	IntProvider experience() {
		return experience;
	}

	List<Block> rocks() {
		return rocks;
	}
}
