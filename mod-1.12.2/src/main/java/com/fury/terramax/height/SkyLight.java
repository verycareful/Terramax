// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.EnumSkyBlock;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.storage.ExtendedBlockStorage;

/** Sky light where the game's own way takes too long over the height of a tall world. */
public final class SkyLight {
	private static final int LAST_IN_SECTION = Heights.SECTION - 1;
	private static final int FULL = EnumSkyBlock.SKY.defaultLightValue;

	private SkyLight() {
	}

	/**
	 * Lights a section of air that a chunk has just been given, because light reached into it. The game
	 * goes through the whole chunk for it. A block high over a valley makes a hundred such sections at
	 * once, and going through a tall chunk for each of them stops the game for most of a second.
	 *
	 * @param inside any position in the new section
	 */
	public static void onNewSection(Chunk chunk, BlockPos inside) {
		if (Heights.of(chunk.getWorld()) == Heights.VANILLA) {
			chunk.generateSkylightMap();
			return;
		}
		if (!chunk.getWorld().provider.hasSkyLight()) {
			return;
		}
		ExtendedBlockStorage section = chunk.getBlockStorageArray()[inside.getY() / Heights.SECTION];
		for (int x = 0; x < Heights.SECTION; x++) {
			for (int z = 0; z < Heights.SECTION; z++) {
				lightColumn(chunk, section, x, z);
			}
		}
	}

	private static void lightColumn(Chunk chunk, ExtendedBlockStorage section, int x, int z) {
		int bottom = section.getYLocation();
		int underSky = chunk.getHeightValue(x, z);
		for (int y = Math.max(bottom, underSky); y <= bottom + LAST_IN_SECTION; y++) {
			section.setSkyLight(x, y & LAST_IN_SECTION, z, FULL);
		}
		int light = FULL;
		for (int y = underSky - 1; y >= bottom; y--) {
			BlockPos pos = new BlockPos(chunk.x * Heights.SECTION + x, y, chunk.z * Heights.SECTION + z);
			int opacity = chunk.getBlockLightOpacity(pos);
			// Light that has once been weakened loses one more with every block, even in air.
			light -= opacity == 0 && light != FULL ? 1 : opacity;
			if (light <= 0) {
				return;
			}
			if (y <= bottom + LAST_IN_SECTION) {
				section.setSkyLight(x, y & LAST_IN_SECTION, z, light);
				chunk.getWorld().notifyLightSet(pos);
			}
		}
	}
}
