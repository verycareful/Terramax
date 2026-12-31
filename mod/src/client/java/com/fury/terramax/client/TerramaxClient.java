// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client;

import com.fury.terramax.client.debug.PlaceDebugEntry;
import com.fury.terramax.client.loading.LandInMaking;
import com.fury.terramax.client.loading.LandPause;

import net.fabricmc.api.ClientModInitializer;

public class TerramaxClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		PlaceDebugEntry.register();
		LandInMaking.register();
		LandPause.register();
	}
}
