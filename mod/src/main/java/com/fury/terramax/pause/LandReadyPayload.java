// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.pause;

import com.fury.terramax.Terramax;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Tells a player that they are let go. */
public record LandReadyPayload() implements CustomPacketPayload {
	public static final Type<LandReadyPayload> TYPE = new Type<>(Terramax.id("land_ready"));
	public static final StreamCodec<FriendlyByteBuf, LandReadyPayload> CODEC =
			StreamCodec.unit(new LandReadyPayload());

	@Override
	public Type<LandReadyPayload> type() {
		return TYPE;
	}
}
