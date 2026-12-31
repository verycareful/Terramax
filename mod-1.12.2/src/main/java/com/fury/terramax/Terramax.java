// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax;

import com.fury.terramax.height.HeightRecord;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;

/** The mod for Minecraft 1.12.2. Its name and version come from {@code mcmod.info}. */
@Mod(modid = Terramax.MOD_ID, useMetadata = true)
public final class Terramax {
	public static final String MOD_ID = "terramax";

	@Mod.EventHandler
	public void onPreInitialization(FMLPreInitializationEvent event) {
		MinecraftForge.EVENT_BUS.register(HeightRecord.class);
	}
}
