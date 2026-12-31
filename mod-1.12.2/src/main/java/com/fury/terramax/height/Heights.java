// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.Entity;
import net.minecraft.network.NetHandlerPlayServer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;
import net.minecraft.world.WorldType;
import net.minecraft.world.storage.WorldInfo;

/**
 * How tall a world is. The patched game calls these methods in the places where it has a fixed 256
 * of its own, so in a world of the usual height each of them gives the number that stood there.
 */
public final class Heights {
	/** The height of every world that doesn't ask for another. */
	public static final int VANILLA = 256;

	/**
	 * The most a world can have. A saved section is numbered by a signed byte and a position in a
	 * packet has 12 signed bits for its height: both end at 2,047.
	 */
	public static final int MAX = 2048;

	/** Blocks along each side of a section. */
	public static final int SECTION = 16;

	private static final int COLUMNS_IN_CHUNK = SECTION * SECTION;
	private static final int VANILLA_HEIGHT_MASK = 255;
	private static final int ALL_BITS = -1;

	private Heights() {
	}

	/** The height a world gets when it is created or opened. */
	public static int choose(WorldInfo info, WorldProvider provider) {
		WorldType type = info == null ? null : info.getTerrainType();
		if (!(type instanceof TallWorldType)) {
			return VANILLA;
		}
		int height = ((TallWorldType) type).worldHeight(provider.getDimension());
		if (height < VANILLA || height > MAX || height % SECTION != 0) {
			throw new IllegalStateException("World type " + type.getName() + " asks for a height of " + height
					+ ", which is not a multiple of " + SECTION + " from " + VANILLA + " to " + MAX);
		}
		return height;
	}

	/** The first height above the world. */
	public static int of(World world) {
		return world == null ? VANILLA : ((TallWorld) world).terramax$height();
	}

	/** The highest block in the world. */
	public static int top(World world) {
		return of(world) - 1;
	}

	public static int sections(World world) {
		return of(world) / SECTION;
	}

	/** How many steps a chunk takes to go through all its light: one for each column of each section. */
	public static int lightChecks(World world) {
		return sections(world) * COLUMNS_IN_CHUNK;
	}

	/**
	 * What the game masks a column's stored height with before it relights the column. The usual mask
	 * reads 256 as 0, and worlds of the usual height keep that.
	 */
	public static int storedHeightMask(World world) {
		return of(world) == VANILLA ? VANILLA_HEIGHT_MASK : ALL_BITS;
	}

	/** What the game masks a random number with to get a height at which a cave may be heard. */
	public static int randomHeightMask(World world) {
		return Integer.highestOneBit(of(world)) - 1;
	}

	public static double exactly(World world) {
		return of(world);
	}

	public static double exactlyTop(World world) {
		return top(world);
	}

	public static double exactlyAround(Entity entity) {
		return of(entity.world);
	}

	public static int around(ICommandSender sender) {
		return of(sender.getEntityWorld());
	}

	/**
	 * The height up to which a player may build. The server's own setting ends at 256, so in a tall
	 * world that value stands for the whole height. A lower one was set on purpose and holds.
	 */
	public static int buildLimit(MinecraftServer server, NetHandlerPlayServer connection) {
		int setting = server.getBuildLimit();
		return setting < VANILLA ? setting : Math.max(setting, of(connection.player.world));
	}
}
