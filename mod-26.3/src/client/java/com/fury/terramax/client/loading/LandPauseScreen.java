// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import com.fury.terramax.core.world.LandMap;
import com.fury.terramax.core.world.TerramaxWorld;
import com.fury.terramax.pause.LandWaitPayload;

import java.util.Optional;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;

import org.jspecify.annotations.Nullable;

/**
 * Tells a player that they are safe while the land they are about to reach is made, with a map of it.
 *
 * <p>Pauses a world of the player's own. Where the game does not make the land itself there is no map.
 */
final class LandPauseScreen extends Screen {
	private static final Component TITLE = Component.translatable("terramax.pause.title");
	private static final Component PAUSED = Component.translatable("terramax.pause.paused");
	private static final Component GUARDED = Component.translatable("terramax.pause.guarded");
	private static final Component MENU = Component.translatable("terramax.pause.menu");

	private static final int MARGIN = 20;
	private static final int GAP = 8;
	private static final float LARGE = 2.0F;

	/** Pixels of the painted map from north to south. */
	private static final int MAP_DEPTH = 384;

	/** Most of the screen that the map takes, from side to side and from top to bottom. */
	private static final double MAP_WIDTH_SHARE = 0.46;
	private static final double MAP_HEIGHT_SHARE = 0.7;

	/** Widest that lines of text get. */
	private static final int TEXT_WIDTH = 240;

	private static final double FADE_MILLIS = 600.0;
	/** Laid over the world behind, so that text can be read before a bright sky. */
	private static final int SHADE = 0xA80B0E0A;
	private static final int MARK = 0xFFFFFFFF;
	private static final int MARK_EDGE = 0xFF000000;

	private final long opened;
	private final LoadProgress progress;
	private final Tips tips = new Tips();
	private LandWaitPayload state;
	private @Nullable LandPainter painter;
	private long last = Util.getMillis();
	private double mapShown;

	/** @param opened when the wait began, in milliseconds of the game's clock */
	LandPauseScreen(final LandWaitPayload state, final long opened) {
		super(TITLE);
		this.state = state;
		this.opened = opened;
		this.progress = new LoadProgress(last, LoadStep.RIVERS);
	}

	void update(final LandWaitPayload now) {
		state = now;
	}

	@Override
	protected void init() {
		if (painter == null && LandInMaking.ownWorld().isPresent()) {
			painter = new LandPainter(MAP_DEPTH);
		}
	}

	@Override
	public void removed() {
		super.removed();

		if (painter != null) {
			painter.close();
			painter = null;
		}
	}

	/** Leads to the game's menu, so that nobody is kept from leaving. */
	@Override
	public void onClose() {
		minecraft.gui.setScreen(new PauseScreen(true));
	}

	@Override
	public Component getNarrationMessage() {
		return Component.empty().append(TITLE).append(". ").append(promise());
	}

	private Component promise() {
		return minecraft.isPaused() ? PAUSED : GUARDED;
	}

	@Override
	public void extractBackground(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
		super.extractBackground(graphics, mouseX, mouseY, a);
		graphics.fill(0, 0, width, height, SHADE);
	}

	@Override
	public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		long now = Util.getMillis();
		progress.updateLand(now, state.now());
		LandMap map = painter == null ? null : lookAndShow(painter);
		mapShown = map == null ? 0.0 : Math.min(1.0, mapShown + (now - last) / FADE_MILLIS);
		last = now;

		int mapWidth = painter == null ? 0 : (int) Math.min(width * MAP_WIDTH_SHARE,
				height * MAP_HEIGHT_SHARE * LandPainter.WIDTH / MAP_DEPTH);
		int gap = painter == null ? 0 : MARGIN;
		int textWidth = Math.min(TEXT_WIDTH, width - 2 * MARGIN - mapWidth - gap);
		int left = (width - mapWidth - gap - textWidth) / 2;

		if (painter != null) {
			drawMap(graphics, map, left, mapWidth);
		}

		drawText(graphics, left + mapWidth + gap, textWidth);
	}

	private @Nullable LandMap lookAndShow(final LandPainter with) {
		Optional<TerramaxWorld> world = LandInMaking.ownWorld();
		world.ifPresent(own -> with.look(
				new LandPainter.Subject(own, state.x(), state.z(), own.watch().now().isEmpty())));

		return with.show();
	}

	private void drawMap(final GuiGraphicsExtractor graphics, final @Nullable LandMap map, final int left, final int across) {
		int down = across * MAP_DEPTH / LandPainter.WIDTH;
		int top = (height - down) / 2;
		graphics.fill(left - 1, top - 1, left + across + 1, top + down + 1, LoadingParts.BAR_FRAME);
		graphics.fill(left, top, left + across, top + down, MARK_EDGE);

		if (map == null) {
			return;
		}

		float scale = (float) across / LandPainter.WIDTH;
		graphics.pose().pushMatrix();
		graphics.pose().translate(left, top);
		graphics.pose().scale(scale, scale);
		graphics.blit(RenderPipelines.GUI_TEXTURED, LandPainter.TEXTURE, 0, 0, 0.0F, 0.0F,
				LandPainter.WIDTH, MAP_DEPTH, LandPainter.WIDTH, MAP_DEPTH, ARGB.white((float) mapShown));
		graphics.pose().popMatrix();

		int markX = left + (int) (map.pixelX(state.x()) * scale);
		int markY = top + (int) (map.pixelZ(state.z()) * scale);
		graphics.fill(markX - 2, markY - 2, markX + 3, markY + 3, MARK_EDGE);
		graphics.fill(markX - 1, markY - 1, markX + 2, markY + 2, MARK);
	}

	private void drawText(final GuiGraphicsExtractor graphics, final int left, final int across) {
		Component tip = tips.at(last);
		int lines = lines(promise(), across) + lines(progress.step().mood(), across)
				+ lines(progress.work(), across) + lines(tip, across) + lines(MENU, across);
		int y = Math.max(GAP, (height - Math.round(LoadingParts.LINE * LARGE) - lines * LoadingParts.LINE_STEP
				- LoadingParts.BAR_HEIGHT - 6 * GAP) / 2);

		float large = Math.min(LARGE, (float) across / font.width(TITLE));
		graphics.pose().pushMatrix();
		graphics.pose().translate(left, y);
		graphics.pose().scale(large, large);
		graphics.text(font, TITLE, 0, 0, LoadingParts.LARGE_TEXT, false);
		graphics.pose().popMatrix();
		y += Math.round(LoadingParts.LINE * LARGE) + GAP;

		y = drawLines(graphics, promise(), left, y, across, LoadingParts.LARGE_TEXT) + GAP;
		y = drawLines(graphics, progress.step().mood(), left, y, across, LoadingParts.LARGE_TEXT) + GAP;

		int right = left + across;
		LoadingParts.drawBar(graphics, left, y, right - LoadingParts.CLOCK_WIDTH, progress.bar());
		Component clock = LoadingParts.clock(last - opened);
		graphics.text(font, clock, right - font.width(clock), y - 1, LoadingParts.LARGE_TEXT, false);
		y += LoadingParts.BAR_HEIGHT + GAP;

		y = drawLines(graphics, progress.work(), left, y, across, LoadingParts.SMALL_TEXT) + GAP;
		y = drawLines(graphics, tip, left, y, across, LoadingParts.TIP_TEXT) + GAP;
		drawLines(graphics, MENU, left, y, across, LoadingParts.SMALL_TEXT);
	}

	private int lines(final Component text, final int across) {
		return font.split(text, across).size();
	}

	/** Gives the height under the last line. */
	private int drawLines(
			final GuiGraphicsExtractor graphics, final Component text, final int left, final int top,
			final int across, final int colour) {
		int y = top;

		for (var line : font.split(text, across)) {
			graphics.text(font, line, left, y, colour, false);
			y += LoadingParts.LINE_STEP;
		}

		return y;
	}
}
