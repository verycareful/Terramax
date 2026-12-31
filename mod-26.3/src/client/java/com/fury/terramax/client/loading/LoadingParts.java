// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** What the screens that show land in the making have in common. */
final class LoadingParts {
	static final int LINE = 9;
	static final int LINE_STEP = 11;
	static final int BAR_HEIGHT = 5;
	static final int CLOCK_WIDTH = 32;

	static final int LARGE_TEXT = 0xFFF4F5EE;
	static final int SMALL_TEXT = 0xFFC3C9B8;
	static final int TIP_TEXT = 0xFFF3DC8A;
	static final int BAR_FRAME = 0xFFD8DCCF;
	private static final int BAR_EMPTY = 0xFF000000;
	private static final int BAR_FULL = 0xFF8ECB4F;

	private static final long MILLIS_PER_SECOND = 1_000L;
	private static final long SECONDS_PER_MINUTE = 60L;

	private LoadingParts() {
	}

	/** @param share how much of the bar is full, from 0 to 1 */
	static void drawBar(
			final GuiGraphicsExtractor graphics, final int left, final int y, final int right, final double share) {
		graphics.fill(left, y, right, y + BAR_HEIGHT, BAR_FRAME);
		graphics.fill(left + 1, y + 1, right - 1, y + BAR_HEIGHT - 1, BAR_EMPTY);
		int full = (int) Math.round((right - left - 2) * share);
		graphics.fill(left + 1, y + 1, left + 1 + full, y + BAR_HEIGHT - 1, BAR_FULL);
	}

	/** Minutes and seconds. */
	static Component clock(final long millis) {
		long seconds = millis / MILLIS_PER_SECOND;

		return Component.literal("%d:%02d".formatted(seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE));
	}
}
