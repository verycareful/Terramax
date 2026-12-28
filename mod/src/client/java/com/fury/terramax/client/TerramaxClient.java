package com.fury.terramax.client;

import com.fury.terramax.client.debug.PlaceDebugEntry;

import net.fabricmc.api.ClientModInitializer;

public class TerramaxClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		PlaceDebugEntry.register();
	}
}
