// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.pause;

import com.fury.terramax.Terramax;
import com.fury.terramax.core.watch.LandStep;
import com.fury.terramax.core.watch.LandWatch;

import java.util.Optional;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Tells a player that they are kept safe while land is made, and how far it is. Sent again and again
 * until {@link LandReadyPayload} ends it.
 *
 * @param x   where the land is made, in blocks
 * @param now what is being done, or empty while that is not known
 */
public record LandWaitPayload(double x, double z, Optional<LandWatch.Now> now) implements CustomPacketPayload {
	public static final Type<LandWaitPayload> TYPE = new Type<>(Terramax.id("land_wait"));
	public static final StreamCodec<FriendlyByteBuf, LandWaitPayload> CODEC =
			CustomPacketPayload.codec(LandWaitPayload::write, LandWaitPayload::read);

	private void write(final FriendlyByteBuf out) {
		out.writeDouble(x);
		out.writeDouble(z);
		out.writeBoolean(now.isPresent());
		now.ifPresent(at -> {
			out.writeEnum(at.step());
			out.writeDouble(at.done());
			out.writeEnum(at.unit());
			out.writeVarInt(at.part());
			out.writeVarInt(at.of());
		});
	}

	private static LandWaitPayload read(final FriendlyByteBuf in) {
		return new LandWaitPayload(in.readDouble(), in.readDouble(),
				in.readBoolean() ? Optional.of(readNow(in)) : Optional.empty());
	}

	private static LandWatch.Now readNow(final FriendlyByteBuf in) {
		return new LandWatch.Now(in.readEnum(LandStep.class), in.readDouble(),
				in.readEnum(LandWatch.Unit.class), in.readVarInt(), in.readVarInt());
	}

	@Override
	public Type<LandWaitPayload> type() {
		return TYPE;
	}
}
