// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.geology.Rock;
import com.fury.terramax.core.geology.SandstoneKind;
import com.fury.terramax.core.world.WorldSettings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import java.util.function.DoubleFunction;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

import org.jspecify.annotations.Nullable;

/**
 * Turns solid ground into the rocks that lie there.
 *
 * @param generationVersion the version the world was created with, saved with the world
 */
public record RockRule(int generationVersion) implements MaterialRule {
	public static final MapCodec<RockRule> CODEC =
			Codec.intRange(1, WorldSettings.CURRENT_GENERATION_VERSION)
					.fieldOf("generation_version")
					.xmap(RockRule::new, RockRule::generationVersion);

	/** The rule as a new world gets it. */
	public static RockRule current() {
		return new RockRule(WorldSettings.CURRENT_GENERATION_VERSION);
	}

	@Override
	public RuleEvaluator compile(final MaterialRuleContext context) {
		return new Evaluator(((TerrainSource) (Object) context).terramax$columns(generationVersion));
	}

	@Override
	public MapCodec<RockRule> codec() {
		return CODEC;
	}

	/** Asked for one column after another, each from the top down, by a single thread. */
	private static final class Evaluator implements RuleEvaluator {
		private final TerrainColumns columns;
		private @Nullable DoubleFunction<Rock> rocks;
		private SandstoneKind sandstone;
		private int columnX;
		private int columnZ;

		private Evaluator(final TerrainColumns columns) {
			this.columns = columns;
		}

		/** Null leaves the block as it is, which saves writing stone over stone. */
		@Override
		public @Nullable BlockState tryApply(final int blockX, final int blockY, final int blockZ) {
			if (rocks == null || blockX != columnX || blockZ != columnZ) {
				rocks = columns.rocksAt(blockX, blockZ);
				sandstone = columns.sandstoneAt(blockX, blockZ);
				columnX = blockX;
				columnZ = blockZ;
			}

			BlockState block = RockBlocks.of(rocks.apply(TerrainColumns.middleOf(blockY)), sandstone);

			return block == RockBlocks.FILL ? null : block;
		}
	}
}
