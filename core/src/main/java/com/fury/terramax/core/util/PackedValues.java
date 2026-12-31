// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Square grids of numbers, written so that they compress well and come back to the last bit.
 *
 * <p>Neighbouring nodes hold nearly the same value, so each is written as its difference from
 * what the three before it suggest. All lowest bytes come first, then all second ones: the high
 * bytes are mostly zero, and compress to almost nothing once they stand together. The
 * arithmetic is on the raw bits, where nothing is rounded.
 */
public final class PackedValues {
	private PackedValues() {
	}

	public static void writeFloats(
			final DataOutputStream out, final float[] values, final int size) throws IOException {
		long[] bits = new long[values.length];

		for (int c = 0; c < bits.length; c++) {
			bits[c] = Float.floatToRawIntBits(values[c]);
		}

		write(out, bits, size, Float.BYTES);
	}

	public static float[] readFloats(final DataInputStream in, final int size) throws IOException {
		long[] bits = read(in, size, Float.BYTES);
		float[] values = new float[bits.length];

		for (int c = 0; c < bits.length; c++) {
			values[c] = Float.intBitsToFloat((int) bits[c]);
		}

		return values;
	}

	public static void writeDoubles(
			final DataOutputStream out, final double[] values, final int size) throws IOException {
		long[] bits = new long[values.length];

		for (int c = 0; c < bits.length; c++) {
			bits[c] = Double.doubleToRawLongBits(values[c]);
		}

		write(out, bits, size, Double.BYTES);
	}

	public static double[] readDoubles(final DataInputStream in, final int size) throws IOException {
		long[] bits = read(in, size, Double.BYTES);
		double[] values = new double[bits.length];

		for (int c = 0; c < bits.length; c++) {
			values[c] = Double.longBitsToDouble(bits[c]);
		}

		return values;
	}

	private static void write(
			final DataOutputStream out, final long[] bits, final int size, final int width)
			throws IOException {
		int unused = Long.SIZE - width * Byte.SIZE;
		byte[] bytes = new byte[bits.length * width];

		for (int c = 0; c < bits.length; c++) {
			long difference = (bits[c] - suggested(bits, size, c)) << unused >> unused;

			// The sign moves to the lowest bit, so that small negative numbers have zero high bytes.
			long folded = difference << 1 ^ difference >> Long.SIZE - 1;

			for (int b = 0; b < width; b++) {
				bytes[b * bits.length + c] = (byte) (folded >>> b * Byte.SIZE);
			}
		}

		out.write(bytes);
	}

	private static long[] read(final DataInputStream in, final int size, final int width)
			throws IOException {
		long[] bits = new long[size * size];
		byte[] bytes = new byte[bits.length * width];
		in.readFully(bytes);

		for (int c = 0; c < bits.length; c++) {
			long folded = 0L;

			for (int b = 0; b < width; b++) {
				folded |= Byte.toUnsignedLong(bytes[b * bits.length + c]) << b * Byte.SIZE;
			}

			// Bits above the width differ from what was written, and callers drop them.
			bits[c] = suggested(bits, size, c) + (folded >>> 1 ^ -(folded & 1L));
		}

		return bits;
	}

	/** What a plane through the three nodes before this one gives here. */
	private static long suggested(final long[] bits, final int size, final int c) {
		long west = c % size > 0 ? bits[c - 1] : 0L;
		long north = c >= size ? bits[c - size] : 0L;
		long northWest = c % size > 0 && c >= size ? bits[c - size - 1] : 0L;

		return west + north - northWest;
	}
}
