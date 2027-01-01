// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.worldgen;

import com.fury.terramax.core.world.StartChoice;
import com.fury.terramax.core.world.StartClimate;
import com.fury.terramax.core.world.StartLand;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import java.util.Arrays;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** How a world saves where its player wanted to start. */
final class StartCodec {
	static final Codec<StartChoice> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			byName(StartClimate.values()).fieldOf("climate").forGetter(StartChoice::climate),
			byName(StartLand.values()).fieldOf("land").forGetter(StartChoice::land))
			.apply(instance, StartChoice::new));

	private StartCodec() {
	}

	private static <T extends Enum<T>> Codec<T> byName(final T[] values) {
		Map<String, T> byName = Arrays.stream(values)
				.collect(Collectors.toUnmodifiableMap(StartCodec::nameOf, Function.identity()));

		return Codec.STRING.comapFlatMap(name -> byName.containsKey(name)
				? DataResult.success(byName.get(name))
				: DataResult.error(() -> "Unknown start: " + name), StartCodec::nameOf);
	}

	private static String nameOf(final Enum<?> value) {
		return value.name().toLowerCase(Locale.ROOT);
	}
}
