// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax;

import com.fury.terramax.block.TerramaxBlocks;
import com.fury.terramax.command.TerramaxCommands;
import com.fury.terramax.pause.SafePause;
import com.fury.terramax.worldgen.GroundAhead;
import com.fury.terramax.worldgen.GroundOnDisk;
import com.fury.terramax.worldgen.TerramaxWorldgen;

import net.fabricmc.api.ModInitializer;

import net.minecraft.resources.Identifier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Terramax implements ModInitializer {
	public static final String MOD_ID = "terramax";

	// This logger is used to write text to the console and the log file.
	// It is considered best practice to use your mod id as the logger's name.
	// That way, it's clear which mod wrote info, warnings, and errors.
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		TerramaxBlocks.register();
		TerramaxWorldgen.register();
		GroundAhead.register();
		GroundOnDisk.register();
		SafePause.register();
		TerramaxCommands.register();

		LOGGER.info("Terramax initialised");
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
