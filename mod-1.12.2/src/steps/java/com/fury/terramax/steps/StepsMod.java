// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.steps;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;

/** A mod of its own that adds a world to try tall worlds in. It is never part of a release. */
@Mod(modid = StepsMod.MOD_ID, name = "Terramax test world", version = "1", dependencies = "required-after:terramax")
public final class StepsMod {
	static final String MOD_ID = "terramax_steps";

	@Mod.EventHandler
	public void onInitialization(FMLInitializationEvent event) {
		// The game lists every world type that is made.
		new StepsWorldType();
	}
}
