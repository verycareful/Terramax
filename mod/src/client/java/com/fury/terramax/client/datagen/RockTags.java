// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.datagen;

import com.fury.terramax.Terramax;

import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;

/** Terramax's tags for the rocks, by which recipes take any of them. */
final class RockTags {
	/** Whole rock, which does the work of vanilla's stone. */
	static final TagKey<Item> ROCKS = tag("rocks");

	/** Whole rock and cobble, which do the work of vanilla's cobblestone. */
	static final TagKey<Item> ROCKS_AND_COBBLE = tag("rocks_and_cobble");

	/** Smooth rock, which does the work of vanilla's smooth stone. */
	static final TagKey<Item> SMOOTH_ROCKS = tag("smooth_rocks");

	private RockTags() {
	}

	private static TagKey<Item> tag(final String name) {
		return TagKey.create(Registries.ITEM, Terramax.id(name));
	}
}
