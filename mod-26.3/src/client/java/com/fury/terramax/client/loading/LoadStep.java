// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import com.fury.terramax.core.watch.LandStep;

import java.util.Locale;

import net.minecraft.network.chat.Component;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import org.jspecify.annotations.Nullable;

/** The steps of loading a world, in their order, each with its two lines of text. */
enum LoadStep {
	OPEN,
	SEARCH,
	RIVERS,
	VALLEYS,
	WEAR,
	LOOSE_ROCK,
	STREAMS,
	BIOMES,
	ROCK,
	PLANTS,
	LIGHT,
	STAND;

	private final Component mood;
	private final Component work;

	LoadStep() {
		String key = "terramax.loading.step." + name().toLowerCase(Locale.ROOT);
		this.mood = Component.translatable(key + ".mood");
		this.work = Component.translatable(key + ".work");
	}

	static LoadStep of(final LandStep step) {
		return switch (step) {
			case SEARCH -> SEARCH;
			case RIVERS -> RIVERS;
			case VALLEYS -> VALLEYS;
			case WEAR -> WEAR;
			case LOOSE_ROCK -> LOOSE_ROCK;
			case STREAMS -> STREAMS;
		};
	}

	/** What a chunk has to have reached for this step to be over for it, or null for steps not about chunks. */
	@Nullable ChunkStatus chunkStatus() {
		return switch (this) {
			case BIOMES -> ChunkStatus.BIOMES;
			case ROCK -> ChunkStatus.TERRAIN;
			case PLANTS -> ChunkStatus.FEATURES;
			case LIGHT -> ChunkStatus.LIGHT;
			default -> null;
		};
	}

	/** The large line, for the mood. */
	Component mood() {
		return mood;
	}

	/** The small line, which says what is being done. */
	Component work() {
		return work;
	}
}
