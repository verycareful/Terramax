// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.block;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** What can be built from each rock: its stairs, slab and wall, and its smooth, polished, brick and carved forms. */
public final class WorkedStone {
	/** How much harder cobble is than the rock it broke from, as with vanilla's stone. */
	private static final float COBBLE_EXTRA_HARDNESS = 0.5F;

	/** What is carved into each rock: things that lie in it, or that show how it was made. */
	private static final Map<Block, List<String>> CARVINGS = Map.of(
			TerramaxBlocks.LIMESTONE, List.of("ammonite", "scallop", "sea_lily", "starfish"),
			TerramaxBlocks.SANDSTONE, List.of("slanting_sand", "ripples", "scoured_channels", "bird_tracks"),
			TerramaxBlocks.MOUNTAIN_SANDSTONE, List.of("fern", "horsetail", "ginkgo_leaf", "scale_tree_bark"),
			TerramaxBlocks.RIFT_SANDSTONE,
			List.of("cracked_ground", "dinosaur_track", "raindrop_marks", "desert_dunes"),
			TerramaxBlocks.SHALE, List.of("trilobite", "straight_shell", "graptolite", "fish"),
			TerramaxBlocks.GNEISS, List.of("folded_bands", "tight_folds", "eye", "broken_bands"),
			TerramaxBlocks.SCHIST, List.of("garnet", "staurolite_cross", "kyanite_blades", "crumpled_layers"),
			TerramaxBlocks.GRANITE, List.of("quartz_crystals", "feldspar", "tourmaline_star", "mica"),
			TerramaxBlocks.FLOW_BASALT, List.of("lava_columns", "column_cliff", "rope_lava", "pillow_lava"),
			TerramaxBlocks.ASH_STONE, List.of("eruption", "lava_bomb", "ash_hailstones", "crater"));

	public static final List<Worked> ALL = TerramaxBlocks.ROCKS.stream().map(WorkedStone::work).toList();

	private WorkedStone() {
	}

	/** A block and the shapes cut from it. */
	public record Cut(Block block, Block stairs, Block slab, Optional<Block> wall) {
		/** The shapes without the block itself. */
		public Stream<Block> shapes() {
			return Stream.concat(Stream.of(stairs, slab), wall.stream());
		}

		public Stream<Block> all() {
			return Stream.concat(Stream.of(block), shapes());
		}
	}

	/**
	 * Everything made from one rock.
	 *
	 * @param natural the rock itself and its shapes
	 * @param cobbled what the rock breaks into, or empty for one that comes out whole
	 */
	public record Worked(
			Cut natural, Cut smooth, Cut polished, Cut bricks, List<Block> chiseled, Optional<Cut> cobbled) {
		public Block rock() {
			return natural.block();
		}

		/** The rock and its forms, without the carved blocks, which have no shapes. */
		public Stream<Cut> cuts() {
			return Stream.concat(Stream.of(natural, smooth, polished, bricks), cobbled.stream());
		}

		/** Every block made from the rock, without the rock. */
		public Stream<Block> blocks() {
			return Stream.concat(cuts().flatMap(Cut::all), chiseled.stream()).filter(block -> block != rock());
		}
	}

	/** Loading this class registers the blocks. */
	static void register() {
	}

	private static Worked work(final Block rock) {
		String name = BuiltInRegistries.BLOCK.getKey(rock).getPath();

		return new Worked(
				cut(rock, name, true),
				cut(full("smooth_" + name, rock), "smooth_" + name, false),
				cut(full("polished_" + name, rock), "polished_" + name, true),
				cut(full(name + "_bricks", rock), name + "_brick", true),
				CARVINGS.get(rock).stream()
						.map(carving -> full("chiseled_" + name + "_" + carving, rock)).toList(),
				breaksUp(rock) ? Optional.of(cut(cobble("cobbled_" + name, rock), "cobbled_" + name, true))
						: Optional.empty());
	}

	/** A rock harder than vanilla's stone breaks into cobble when it is mined. */
	private static boolean breaksUp(final Block rock) {
		return rock.defaultDestroyTime() > Blocks.STONE.defaultDestroyTime();
	}

	private static Cut cut(final Block block, final String name, final boolean wall) {
		return new Cut(
				block,
				TerramaxBlocks.register(name + "_stairs",
						properties -> new StairBlock(block.defaultBlockState(), properties), like(block)),
				TerramaxBlocks.register(name + "_slab", SlabBlock::new, like(block)),
				wall ? Optional.of(TerramaxBlocks.register(name + "_wall", WallBlock::new, like(block).forceSolidOn()))
						: Optional.empty());
	}

	private static Block full(final String name, final Block rock) {
		return TerramaxBlocks.register(name, Block::new, like(rock));
	}

	private static Block cobble(final String name, final Block rock) {
		return TerramaxBlocks.register(name, Block::new, like(rock)
				.strength(rock.defaultDestroyTime() + COBBLE_EXTRA_HARDNESS, rock.getExplosionResistance()));
	}

	private static BlockBehaviour.Properties like(final Block block) {
		return BlockBehaviour.Properties.ofFullCopy(block);
	}
}
