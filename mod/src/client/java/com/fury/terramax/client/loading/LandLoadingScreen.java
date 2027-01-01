// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.client.start.StartNames;
import com.fury.terramax.core.watch.LandWatch;
import com.fury.terramax.core.watch.Making;
import com.fury.terramax.core.world.LandMap;
import com.fury.terramax.core.world.TerramaxWorld;

import java.util.Arrays;
import java.util.Optional;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.ChunkLoadStatusView;
import net.minecraft.util.ARGB;
import net.minecraft.util.Util;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import org.jspecify.annotations.Nullable;

/**
 * Shows the land from above while it is made, with what is being done to it, the time passed, and
 * something to read.
 *
 * <p>Where the game does not make the world itself there is no map, and the rest shows as it does.
 */
public final class LandLoadingScreen extends LevelLoadingScreen {
	/** Units of the screen around and between the lines of text. */
	private static final int SIDE_MARGIN = 20;
	private static final int BAND_MARGIN = 9;
	private static final int GAP = 6;

	/** How much larger the large line is than the rest, where there is room for it. */
	private static final float LARGE = 2.0F;

	private static final int BAND = 0xDB0B0E0A;
	private static final int BACKDROP = 0xFF0D100C;
	private static final int CHUNK_FRAME = 0xFFFFFFFF;
	private static final int UNMADE = 0x0B0E0A;
	private static final double UNMADE_ALPHA = 0.62;

	/** How far the map zooms in on the start once chunks are made there. */
	private static final double ZOOM = 2.8;

	/** Milliseconds for the map to fade in, for the zoom, and for clouds to gather or part. */
	private static final double FADE_MILLIS = 900.0;
	private static final double ZOOM_MILLIS = 1_600.0;
	private static final double CLOUD_MILLIS = 2_500.0;

	/** Milliseconds in which the map comes most of the way to a new place. */
	private static final double PAN_MILLIS = 500.0;

	private static final int CHUNK_BLOCKS = 16;

	/** Lines of the frame around the chunks that fit into a pixel of the map. */
	private static final int FRAME_FINENESS = 6;
	private static final int CHUNK_PIXELS = (int) (CHUNK_BLOCKS / LandPainter.CELL);

	private final long opened = Util.getMillis();
	private final LoadProgress progress = new LoadProgress(opened);
	private final Tips tips = new Tips();
	private LevelLoadTracker tracker;
	private @Nullable LandPainter painter;
	private @Nullable Clouds clouds;

	private long last = opened;
	private double mapShown;
	private double zoomed;
	private double clouded;

	/** The place in the middle of the picture, in blocks, and the map it was set for. */
	private double middleX;
	private double middleZ;
	private @Nullable LandMap middleOn;

	private float large = LARGE;
	private int tipLines = 1;

	public LandLoadingScreen(final LevelLoadTracker tracker) {
		super(tracker, Reason.OTHER);
		this.tracker = tracker;
		LandInMaking.watch();
	}

	@Override
	public void update(final LevelLoadTracker loadTracker, final Reason reason) {
		super.update(loadTracker, reason);
		tracker = loadTracker;
	}

	@Override
	protected void init() {
		int room = width - 2 * SIDE_MARGIN;
		int widest = Arrays.stream(LoadStep.values()).mapToInt(step -> font.width(step.mood())).max().orElse(1);
		int pixels = minecraft.getWindow().getGuiScale();
		// Text only stays sharp at whole pixels.
		large = Math.max(1.0F, Math.min(LARGE, (float) Math.floor((double) room / widest * pixels) / pixels));
		tipLines = Tips.all().stream().mapToInt(tip -> font.split(tip, room).size()).max().orElse(1);

		int depth = (int) Math.ceil(LandPainter.WIDTH * (double) (height + bandHeight()) / width);

		if (painter == null || painter.depth() != depth) {
			closePainter();
			painter = new LandPainter(depth);
			mapShown = 0.0;
			middleOn = null;
		}

		if (clouds == null) {
			clouds = new Clouds();
		}
	}

	@Override
	public void removed() {
		super.removed();
		closePainter();

		if (clouds != null) {
			clouds.close();
			clouds = null;
		}

		LandInMaking.forget();
	}

	private void closePainter() {
		if (painter != null) {
			painter.close();
			painter = null;
		}
	}

	private int bandHeight() {
		return 2 * BAND_MARGIN + Math.round(LoadingParts.LINE * large) + GAP + LoadingParts.BAR_HEIGHT + GAP + LoadingParts.LINE + GAP
				+ LoadingParts.LINE + (tipLines - 1) * LoadingParts.LINE_STEP;
	}

	@Override
	protected void updateNarratedWidget(final NarrationElementOutput output) {
		output.add(NarratedElementType.TITLE, progress.step().mood());
		output.add(NarratedElementType.HINT, progress.step().work());
	}

	@Override
	public void extractBackground(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
		long now = Util.getMillis();
		LoadStep before = progress.step();
		progress.update(now, tracker);

		if (progress.step() != before) {
			triggerImmediateNarration(true);
		}

		LandMap map = painter == null ? null : lookAndShow(painter);
		double passed = now - last;
		last = now;
		mapShown = towards(mapShown, map != null, passed / FADE_MILLIS);
		zoomed = towards(zoomed, progress.isAtChunks() && map != null, passed / ZOOM_MILLIS);
		clouded = towards(clouded, isRaining(), passed / CLOUD_MILLIS);

		if (mapShown < 1.0) {
			super.extractBackground(graphics, mouseX, mouseY, a);
		}

		if (map != null) {
			graphics.nextStratum();
			graphics.fill(0, 0, width, height, ARGB.color((int) (ARGB.alpha(BACKDROP) * mapShown), BACKDROP));
			drawMap(graphics, map, passed);
		}
	}

	private static double towards(final double value, final boolean on, final double step) {
		return Math.clamp(value + (on ? step : -step), 0.0, 1.0);
	}

	/** Tells the painter where to look, and gives the map it has painted. */
	private @Nullable LandMap lookAndShow(final LandPainter with) {
		Optional<TerramaxWorld> world = LandInMaking.world();
		LoadFocus focus = focus();

		if (world.isEmpty() || focus != null && focus.dimension() != Level.OVERWORLD) {
			return null;
		}

		LandWatch watch = world.get().watch();
		Optional<LandWatch.Place> place = focus == null ? watch.lookedAt()
				: Optional.of(new LandWatch.Place(
						focus.chunk().getMiddleBlockX(), focus.chunk().getMiddleBlockZ()));
		place.ifPresent(at -> with.look(new LandPainter.Subject(
				world.get(), at.x(), at.z(), focus != null && watch.now().isEmpty())));

		return with.show();
	}

	private @Nullable LoadFocus focus() {
		return ((LoadFocus.Holder) tracker).terramax$focus();
	}

	/** Whether rain and rivers are worked out, with no land to be seen yet. */
	private static boolean isRaining() {
		return LandInMaking.world().map(TerramaxWorld::watch)
				.filter(watch -> watch.lookedAt().isPresent()
						&& watch.pieces().stream().noneMatch(Making::hasShape))
				.isPresent();
	}

	private void drawMap(final GuiGraphicsExtractor graphics, final LandMap map, final double passed) {
		LoadFocus focus = focus();
		double wantedX = focus == null ? map.middleX() : focus.chunk().getMiddleBlockX();
		double wantedZ = focus == null ? map.middleZ() : focus.chunk().getMiddleBlockZ();
		double share = middleOn == map ? 1.0 - Math.exp(-passed / PAN_MILLIS) : 1.0;
		middleOn = map;
		middleX += (wantedX - middleX) * share;
		middleZ += (wantedZ - middleZ) * share;

		int colour = ARGB.white((float) mapShown);
		float scale = (float) ((double) width / LandPainter.WIDTH * (1.0 + (ZOOM - 1.0) * smoothstep(zoomed)));
		graphics.pose().pushMatrix();
		graphics.pose().translate(width / 2.0F, (height - bandHeight()) / 2.0F);
		graphics.pose().scale(scale, scale);
		graphics.pose().translate((float) -map.pixelX(middleX), (float) -map.pixelZ(middleZ));
		graphics.blit(RenderPipelines.GUI_TEXTURED, LandPainter.TEXTURE, 0, 0, 0.0F, 0.0F,
				LandPainter.WIDTH, map.depth(), LandPainter.WIDTH, map.depth(), colour);

		if (focus != null && zoomed > 0.0) {
			drawChunks(graphics, map, focus);
		}

		graphics.pose().popMatrix();

		if (clouds != null && clouded > 0.0) {
			clouds.draw(graphics, width, height, last, clouded * mapShown);
		}
	}

	/** Darkens the chunks around the start that are not made yet, and frames them all. */
	private void drawChunks(final GuiGraphicsExtractor graphics, final LandMap map, final LoadFocus focus) {
		ChunkLoadStatusView chunks = tracker.statusView();

		if (chunks == null) {
			return;
		}

		int radius = LoadProgress.CHUNK_RADIUS;
		int across = (2 * radius + 1) * CHUNK_PIXELS;
		graphics.pose().translate((float) map.pixelX(focus.chunk().getMinBlockX() - radius * CHUNK_BLOCKS),
				(float) map.pixelZ(focus.chunk().getMinBlockZ() - radius * CHUNK_BLOCKS));

		for (int south = -radius; south <= radius; south++) {
			for (int east = -radius; east <= radius; east++) {
				if (!LoadProgress.hasReached(chunks, east, south, ChunkStatus.LIGHT)) {
					int x = (east + radius) * CHUNK_PIXELS;
					int y = (south + radius) * CHUNK_PIXELS;
					graphics.fill(x, y, x + CHUNK_PIXELS, y + CHUNK_PIXELS,
							ARGB.color((float) (UNMADE_ALPHA * zoomed), UNMADE));
				}
			}
		}

		// The frame is drawn much finer than a pixel of the map.
		float thin = 1.0F / FRAME_FINENESS;
		graphics.pose().scale(thin, thin);
		graphics.outline(0, 0, across * FRAME_FINENESS, across * FRAME_FINENESS,
				ARGB.color((float) zoomed, CHUNK_FRAME));
	}

	/** Says above the map how far out the start is, in a world whose player chose one. */
	private void drawStart(final GuiGraphicsExtractor graphics) {
		LandInMaking.start().flatMap(start -> LandInMaking.world()
				.flatMap(world -> StartNames.newsOf(start, world.seed()))).ifPresent(news -> {
					var lines = font.split(news, width - 2 * SIDE_MARGIN);
					graphics.fill(0, 0, width,
							2 * BAND_MARGIN + LoadingParts.LINE + (lines.size() - 1) * LoadingParts.LINE_STEP, BAND);
					int y = BAND_MARGIN;

					for (var line : lines) {
						graphics.text(font, line, SIDE_MARGIN, y, LoadingParts.LARGE_TEXT, false);
						y += LoadingParts.LINE_STEP;
					}
				});
	}

	@Override
	public void extractRenderState(final GuiGraphicsExtractor graphics, final int mouseX, final int mouseY, final float a) {
		drawStart(graphics);
		int right = width - SIDE_MARGIN;
		int y = height - bandHeight();
		graphics.fill(0, y, width, height, BAND);
		y += BAND_MARGIN;

		graphics.pose().pushMatrix();
		graphics.pose().translate(SIDE_MARGIN, y);
		graphics.pose().scale(large, large);
		graphics.text(font, progress.step().mood(), 0, 0, LoadingParts.LARGE_TEXT, false);
		graphics.pose().popMatrix();
		y += Math.round(LoadingParts.LINE * large) + GAP;

		LoadingParts.drawBar(graphics, SIDE_MARGIN, y, right - LoadingParts.CLOCK_WIDTH, progress.bar());
		Component clock = LoadingParts.clock(last - opened);
		graphics.text(font, clock, right - font.width(clock), y - 1, LoadingParts.LARGE_TEXT, false);
		y += LoadingParts.BAR_HEIGHT + GAP;

		graphics.text(font, progress.work(), SIDE_MARGIN, y, LoadingParts.SMALL_TEXT, false);
		y += LoadingParts.LINE + GAP;

		for (var line : font.split(tips.at(last), right - SIDE_MARGIN)) {
			graphics.text(font, line, SIDE_MARGIN, y, LoadingParts.TIP_TEXT, false);
			y += LoadingParts.LINE_STEP;
		}
	}
}
