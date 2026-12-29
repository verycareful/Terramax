// SPDX-License-Identifier: Apache-2.0
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client;

import com.fury.terramax.client.debug.PlaceDebugEntry;

import net.fabricmc.api.ClientModInitializer;

public class TerramaxClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		PlaceDebugEntry.register();
	}
}
