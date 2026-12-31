// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.erosion.GroundCover;
import com.fury.terramax.core.world.WorldSettings;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;

import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.material.MaterialRuleContext;
import net.minecraft.world.level.levelgen.material.rule.MaterialRule;
import net.minecraft.world.level.levelgen.material.rule.RuleEvaluator;

import org.jspecify.annotations.Nullable;

/**
 * Lays soil, sand, gravel and snow over the rock. Goes in front of {@link RockRule}.
 *
 * @param generationVersion the version the world was created with, saved with the world
 */
public record CoverRule(int generationVersion) implements MaterialRule {
	public static final MapCodec<CoverRule> CODEC =
			Codec.intRange(1, WorldSettings.CURRENT_GENERATION_VERSION)
					.fieldOf("generation_version")
					.xmap(CoverRule::new, CoverRule::generationVersion);

	/** The rule as a new world gets it. */
	public static CoverRule current() {
		return new CoverRule(WorldSettings.CURRENT_GENERATION_VERSION);
	}

	@Override
	public RuleEvaluator compile(final MaterialRuleContext context) {
		return new Evaluator(((TerrainSource) (Object) context).terramax$columns(generationVersion));
	}

	@Override
	public MapCodec<CoverRule> codec() {
		return CODEC;
	}

	/** Asked for one column after another, each from the top down, by a single thread. */
	private static final class Evaluator implements RuleEvaluator {
		private final TerrainColumns columns;
		private @Nullable GroundCover cover;
		private int topY;
		private int columnX;
		private int columnZ;

		private Evaluator(final TerrainColumns columns) {
			this.columns = columns;
		}

		/** Null leaves the block to the rocks. */
		@Override
		public @Nullable BlockState tryApply(final int blockX, final int blockY, final int blockZ) {
			if (cover == null || blockX != columnX || blockZ != columnZ) {
				cover = columns.coverAt(blockX, blockZ);
				topY = TerrainColumns.topBlockOf(columns.at(blockX, blockZ).surface());
				columnX = blockX;
				columnZ = blockZ;
			}

			return CoverBlocks.at(cover, topY - blockY);
		}
	}
}
