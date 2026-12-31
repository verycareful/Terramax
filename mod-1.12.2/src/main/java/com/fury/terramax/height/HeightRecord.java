// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.World;
import net.minecraft.world.storage.MapStorage;
import net.minecraft.world.storage.WorldSavedData;
import net.minecraftforge.event.world.WorldEvent;
import net.minecraftforge.fml.common.StartupQuery;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/**
 * Keeps with each tall world how tall it is. The game throws away a chunk that reaches above its
 * world and generates it anew, so a world opened with less height than it was made with would lose
 * what players built. Such a world is refused instead.
 */
public final class HeightRecord extends WorldSavedData {
	private static final String NAME = "terramax_height";
	private static final String HEIGHT = "height";

	private int height;

	/** The game creates it by reflection when it reads the world's files. */
	public HeightRecord(String name) {
		super(name);
	}

	@SubscribeEvent
	public static void onWorldLoad(WorldEvent.Load event) {
		World world = event.getWorld();
		if (world.isRemote) {
			return;
		}
		int recorded = check(world.getPerWorldStorage(), Heights.of(world));
		if (recorded > Heights.of(world)) {
			StartupQuery.notify("This world was made " + recorded + " blocks tall, and Terramax would now open it at "
					+ Heights.of(world) + ".\n\nEverything above that would be lost, so the world stays closed.\n"
					+ "Open it with the version of Terramax that made it.");
			StartupQuery.abort();
		}
	}

	/**
	 * Notes the height of a world that is taller than usual.
	 *
	 * @return the greatest height the world was ever opened with, this time included
	 */
	static int check(MapStorage storage, int height) {
		HeightRecord record = (HeightRecord) storage.getOrLoadData(HeightRecord.class, NAME);
		if (record == null) {
			if (height == Heights.VANILLA) {
				return height;
			}
			record = new HeightRecord(NAME);
			storage.setData(NAME, record);
		}
		if (record.height < height) {
			record.height = height;
			record.markDirty();
		}
		return record.height;
	}

	@Override
	public void readFromNBT(NBTTagCompound tag) {
		height = tag.getInteger(HEIGHT);
	}

	@Override
	public NBTTagCompound writeToNBT(NBTTagCompound tag) {
		tag.setInteger(HEIGHT, height);
		return tag;
	}
}
