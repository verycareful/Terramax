package com.fury.terramax.core.erosion;

/** The loose ground of a window's usable middle, in one byte a node for each value. */
record KeptDebris(Bytes depths, Bytes rubble) {
	/** Blocks to a step of a kept depth. Deeper than 255 steps is kept as 255. */
	private static final double DEPTH_STEP = 0.1;

	private static final double SHARE_STEP = 1.0 / 255.0;

	static KeptDebris of(
			final ErosionGrid grid, final DebrisStage debris, final long seed,
			final double centreX, final double centreZ, final double half) {
		KeptHeights.Part part = KeptHeights.Part.of(grid, centreX, centreZ, half);

		return new KeptDebris(
				Bytes.of(grid, part, seed, debris.loose, DEPTH_STEP),
				Bytes.of(grid, part, seed, debris.fallen, SHARE_STEP));
	}

	LooseGround at(final double x, final double z) {
		return new LooseGround(
				Math.max(0.0, depths.heightAt(x, z)), Math.clamp(rubble.heightAt(x, z), 0.0, 1.0));
	}

	/** One value a node, read back in the same way as heights. */
	private static final class Bytes extends JitteredNodes {
		private static final int MAX = 255;

		private final byte[] steps;
		private final double step;

		private Bytes(final ErosionGrid grid, final KeptHeights.Part part, final long seed,
				final byte[] steps, final double step) {
			super(seed, grid.cell, part.size(),
					grid.firstX + part.fromI(), grid.firstZ + part.fromJ());
			this.steps = steps;
			this.step = step;
		}

		static Bytes of(final ErosionGrid grid, final KeptHeights.Part part, final long seed,
				final double[] values, final double step) {
			byte[] steps = new byte[part.size() * part.size()];

			for (int c = 0; c < steps.length; c++) {
				steps[c] = (byte) Math.min(MAX, Math.round(values[part.node(grid, c)] / step));
			}

			return new Bytes(grid, part, seed, steps, step);
		}

		@Override
		double nodeX(final int i, final int j) {
			return placeX(i, j);
		}

		@Override
		double nodeZ(final int i, final int j) {
			return placeZ(i, j);
		}

		@Override
		double height(final int i, final int j) {
			return (steps[j * size + i] & MAX) * step;
		}
	}
}
