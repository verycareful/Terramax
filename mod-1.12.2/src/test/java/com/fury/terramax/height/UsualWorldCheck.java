// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import java.util.Arrays;
import java.util.concurrent.Callable;

import net.minecraft.init.Blocks;
import net.minecraft.network.play.server.SPacketChunkData;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldType;

/** What a world of the usual height does, as one line that the patches must not change. */
public final class UsualWorldCheck implements Callable<String> {
	private static final int[] GROUNDS = {64, 120, 240};
	private static final int SEEDS = 3;

	public UsualWorldCheck(String folder) {
	}

	@Override
	public String call() {
		LooseWorld.startGame();
		StringBuilder result = new StringBuilder();
		for (int ground : GROUNDS) {
			for (int seed = 0; seed < SEEDS; seed++) {
				Scene scene = new Scene(WorldType.DEFAULT, ground);
				scene.build(seed);
				result.append(Long.toHexString(scene.digest())).append(' ');
				result.append(Arrays.hashCode(Packets.bytes(new SPacketChunkData(scene.world().getChunk(1, 1), 0xFFFF))))
						.append(' ');
				result.append(Arrays.hashCode(Packets.bytes(new SPacketChunkData(scene.world().getChunk(1, 1), 0xF0))))
						.append(' ');
			}
		}
		LooseWorld world = new Scene(WorldType.DEFAULT, 64).world();
		for (int y : new int[] {-1, 0, 255, 256, 257}) {
			result.append(world.setBlockState(new BlockPos(20, y, 20), Blocks.GLASS.getDefaultState()) ? 'y' : 'n');
		}
		return result.append(' ').append(world.getHeight()).append(' ').append(world.getActualHeight())
				.append(' ').append(world.getChunk(0, 0).getBlockStorageArray().length).toString();
	}
}
