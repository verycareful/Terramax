// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.block.Ore;

import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalItemTags;

import net.minecraft.tags.BlockItemTagId;
import net.minecraft.tags.BlockItemTags;

/** The tags for the blocks and items of each ore: vanilla's, or the common one where it has none. */
final class OreTags {
	private OreTags() {
	}

	static BlockItemTagId of(final Ore ore) {
		return switch (ore) {
			case COAL -> BlockItemTags.COAL_ORES;
			case IRON -> BlockItemTags.IRON_ORES;
			case COPPER -> BlockItemTags.COPPER_ORES;
			case GOLD -> BlockItemTags.GOLD_ORES;
			case REDSTONE -> BlockItemTags.REDSTONE_ORES;
			case LAPIS -> BlockItemTags.LAPIS_ORES;
			case DIAMOND -> BlockItemTags.DIAMOND_ORES;
			case EMERALD -> BlockItemTags.EMERALD_ORES;
			case QUARTZ -> new BlockItemTagId(ConventionalBlockTags.QUARTZ_ORES, ConventionalItemTags.QUARTZ_ORES);
		};
	}
}
