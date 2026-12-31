// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.world.LandMap;
import com.fury.terramax.core.world.TerramaxWorld;

import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import org.jspecify.annotations.Nullable;

/** Paints the map of the land being made, on a thread of its own, into a texture. */
final class LandPainter implements AutoCloseable {
	static final Identifier TEXTURE = Terramax.id("loading_map");

	/** Pixels from west to east, and blocks to each. */
	static final int WIDTH = 512;
	static final double CELL = 8.0;

	/** Blocks that the place looked at may be off the middle before the map is laid out anew. */
	private static final double DRIFT = 700.0;

	private static final long PAUSE_MILLIS = 70L;
	private static final double NANOS_PER_SECOND = 1.0e9;

	private final int depth;
	private final BiomeColours colours;
	private final DynamicTexture texture;
	private volatile @Nullable Subject subject;
	private volatile boolean closed;

	/** The picture finished last, and the map it shows. Guarded by this. */
	private int[] finished;
	private @Nullable LandMap finishedMap;
	private boolean fresh;

	/** The map in the texture. Used by the game's thread alone. */
	private @Nullable LandMap shown;

	/** @param landDone whether the land needed is all there */
	record Subject(TerramaxWorld world, double x, double z, boolean landDone) {
	}

	LandPainter(final int depth) {
		this.depth = depth;
		this.colours = BiomeColours.read();
		this.finished = new int[WIDTH * depth];
		this.texture = new DynamicTexture("Terramax loading map", WIDTH, depth, true);
		Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);

		Thread painter = new Thread(this::paint, "terramax-loading-map");
		painter.setDaemon(true);
		painter.start();
	}

	int depth() {
		return depth;
	}

	void look(final Subject at) {
		subject = at;
	}

	/** Brings the texture up to date, and gives the map it shows. Null while there is none. */
	@Nullable LandMap show() {
		synchronized (this) {
			if (!fresh) {
				return shown;
			}

			NativeImage image = texture.getPixels();

			for (int c = 0; c < finished.length; c++) {
				image.setPixel(c % WIDTH, c / WIDTH, finished[c]);
			}

			shown = finishedMap;
			fresh = false;
		}

		texture.upload();

		return shown;
	}

	private void paint() {
		try {
			paintUntilClosed();
		} catch (InterruptedException stopped) {
			Thread.currentThread().interrupt();
		} catch (RuntimeException failure) {
			Terramax.LOGGER.warn("The loading screen goes on without its map", failure);
		}
	}

	private void paintUntilClosed() throws InterruptedException {
		LandMap map = null;
		int[] picture = new int[WIDTH * depth];
		long last = System.nanoTime();

		while (!closed) {
			Subject at = subject;

			if (at != null) {
				if (map == null || !map.isNearMiddle(at.x(), at.z(), DRIFT)) {
					map = new LandMap(at.world(), at.x(), at.z(), WIDTH, depth, CELL, colours::of);
				}

				long now = System.nanoTime();
				map.paint((now - last) / NANOS_PER_SECOND, at.landDone(), picture);
				last = now;
				picture = finish(picture, map);
			}

			Thread.sleep(PAUSE_MILLIS);
		}
	}

	/** Hands a picture over, and gives back the one before it to paint on. */
	private synchronized int[] finish(final int[] picture, final LandMap map) {
		int[] before = finished;
		finished = picture;
		finishedMap = map;
		fresh = true;

		return before;
	}

	@Override
	public void close() {
		closed = true;
		Minecraft.getInstance().getTextureManager().release(TEXTURE);
	}
}
