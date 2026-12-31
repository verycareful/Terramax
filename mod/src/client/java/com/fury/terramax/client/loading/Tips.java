// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;

/**
 * The tips of the language file, one after another. None comes back until all were shown, also from
 * one loading screen to the next.
 */
final class Tips {
	private static final String KEY = "terramax.loading.tip.";
	private static final long SHOWN_MILLIS = 8_000L;

	private static final List<Component> LEFT = new ArrayList<>();

	private Component tip = Component.empty();
	private long until = Long.MIN_VALUE;

	/** @param now milliseconds on any clock that keeps running */
	Component at(final long now) {
		if (now >= until) {
			tip = next();
			until = now + SHOWN_MILLIS;
		}

		return tip;
	}

	private static Component next() {
		if (LEFT.isEmpty()) {
			LEFT.addAll(all());
			Collections.shuffle(LEFT);
		}

		return LEFT.isEmpty() ? Component.empty() : LEFT.removeLast();
	}

	/** Tips are numbered from 1 without gaps. */
	static List<Component> all() {
		List<Component> tips = new ArrayList<>();

		while (Language.getInstance().has(KEY + (tips.size() + 1))) {
			tips.add(Component.translatable(KEY + (tips.size() + 1)));
		}

		return tips;
	}
}
