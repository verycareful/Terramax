// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import static com.fury.terramax.core.util.Interpolation.lerp;
import static com.fury.terramax.core.util.Interpolation.smoothstep;

import com.fury.terramax.Terramax;

import com.mojang.blaze3d.platform.NativeImage;

import java.util.stream.DoubleStream;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.RandomSource;

/**
 * Clouds that drift over the map while rain and rivers are worked out, when the land itself does not
 * change yet.
 */
final class Clouds implements AutoCloseable {
	private static final Identifier TEXTURE = Terramax.id("loading_clouds");

	/** Pixels along each side. The picture repeats without a seam. */
	private static final int SIDE = 256;

	/** Pixels across the widest shapes in it, and how many times these are halved. */
	private static final int WIDEST = 64;
	private static final int OCTAVES = 5;

	/** Noise from which there is cloud, and that at which it is thickest. */
	private static final double THIN = 0.5;
	private static final double THICK = 0.72;
	private static final double THICKEST = 0.75;

	/** Units of the screen to a pixel of cloud, and the units a second that it drifts. */
	private static final float SCALE = 2.0F;
	private static final double DRIFT_EAST = 7.0;
	private static final double DRIFT_SOUTH = 2.0;

	private static final double MILLIS_PER_SECOND = 1_000.0;
	private static final int WHITE = 0xFFFFFF;
	private static final int ALPHA_SHIFT = 24;
	private static final double FULL = 255.0;

	Clouds() {
		NativeImage image = new NativeImage(SIDE, SIDE, true);
		RandomSource random = RandomSource.create();
		double[] noise = new double[SIDE * SIDE];
		double weight = 0.5;

		for (int octave = 0, cell = WIDEST; octave < OCTAVES; octave++, cell /= 2, weight /= 2.0) {
			add(noise, random, cell, weight);
		}

		for (int c = 0; c < noise.length; c++) {
			double thickness = THICKEST * smoothstep(Math.clamp((noise[c] - THIN) / (THICK - THIN), 0.0, 1.0));
			image.setPixel(c % SIDE, c / SIDE, (int) (FULL * thickness) << ALPHA_SHIFT | WHITE);
		}

		Minecraft.getInstance().getTextureManager()
				.register(TEXTURE, new DynamicTexture(() -> "Terramax loading clouds", image));
	}

	private static void add(final double[] noise, final RandomSource random, final int cell, final double weight) {
		int nodes = SIDE / cell;
		double[] values = DoubleStream.generate(random::nextDouble).limit((long) nodes * nodes).toArray();

		for (int c = 0; c < noise.length; c++) {
			int i = c % SIDE / cell;
			int j = c / SIDE / cell;
			double east = smoothstep((double) (c % SIDE % cell) / cell);
			double south = smoothstep((double) (c / SIDE % cell) / cell);
			int nextI = (i + 1) % nodes;
			int nextJ = (j + 1) % nodes * nodes;
			noise[c] += weight * lerp(
					lerp(values[j * nodes + i], values[j * nodes + nextI], east),
					lerp(values[nextJ + i], values[nextJ + nextI], east), south);
		}
	}

	/** @param share how much of the clouds shows, from 0 to 1 */
	void draw(final GuiGraphicsExtractor graphics, final int width, final int height, final long now, final double share) {
		double seconds = now / MILLIS_PER_SECOND;
		float u = (float) (-seconds * DRIFT_EAST / SCALE % SIDE);
		float v = (float) (-seconds * DRIFT_SOUTH / SCALE % SIDE);
		graphics.pose().pushMatrix();
		graphics.pose().scale(SCALE, SCALE);
		graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, u, v,
				(int) Math.ceil(width / SCALE), (int) Math.ceil(height / SCALE), SIDE, SIDE,
				ARGB.white((float) share));
		graphics.pose().popMatrix();
	}

	@Override
	public void close() {
		Minecraft.getInstance().getTextureManager().release(TEXTURE);
	}
}
