// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.fluvial;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.function.IntConsumer;

/** Channels as line segments, with an index for finding the nearest. */
final class ChannelNetwork {
	private final double originX;
	private final double originZ;
	private final double bucketSize;
	private final int bucketsAcross;
	private final Segment[] segments;

	/** The segments that touch each bucket, by number. */
	private final int[][] buckets;

	/**
	 * One straight piece of a channel, from its upstream end to its downstream one.
	 *
	 * @param e0     bed at the upstream end
	 * @param order  Strahler order
	 * @param stream the stream it is part of, the same whoever worked it out
	 */
	record Segment(
			double x0, double z0, double x1, double z1, double e0, double e1,
			double discharge, int order, long stream) {
		private void writeTo(final DataOutputStream out) throws IOException {
			for (double value : new double[] {x0, z0, x1, z1, e0, e1, discharge}) {
				out.writeDouble(value);
			}

			out.writeInt(order);
			out.writeLong(stream);
		}

		private static Segment readFrom(final DataInputStream in) throws IOException {
			return new Segment(in.readDouble(), in.readDouble(), in.readDouble(), in.readDouble(),
					in.readDouble(), in.readDouble(), in.readDouble(), in.readInt(), in.readLong());
		}
	}

	/** Writes the segments. The rest follows from them. */
	void writeTo(final DataOutputStream out) throws IOException {
		out.writeInt(segments.length);

		for (Segment segment : segments) {
			segment.writeTo(out);
		}
	}

	static Segment[] segmentsFrom(final DataInputStream in) throws IOException {
		Segment[] segments = new Segment[in.readInt()];

		for (int s = 0; s < segments.length; s++) {
			segments[s] = Segment.readFrom(in);
		}

		return segments;
	}

	/**
	 * Indexes the segments of a square. A search may start only so far inside it that it
	 * never looks past the edge.
	 *
	 * @param segments all that touch the square. Their order settles ties
	 */
	ChannelNetwork(
			final Segment[] segments, final double originX, final double originZ,
			final double side, final double bucketSize) {
		this.segments = segments;
		this.originX = originX;
		this.originZ = originZ;
		this.bucketSize = bucketSize;
		this.bucketsAcross = (int) Math.ceil(side / bucketSize);
		this.buckets = new int[bucketsAcross * bucketsAcross][];
		indexSegments();
	}

	int size() {
		return segments.length;
	}

	Segment segment(final int s) {
		return segments[s];
	}

	private void indexSegments() {
		int[] counts = new int[buckets.length];

		for (int s = 0; s < segments.length; s++) {
			forEachBucket(s, bucket -> counts[bucket]++);
		}

		for (int b = 0; b < counts.length; b++) {
			buckets[b] = new int[counts[b]];
		}

		int[] filled = new int[counts.length];

		for (int s = 0; s < segments.length; s++) {
			int segment = s;
			forEachBucket(s, bucket -> buckets[bucket][filled[bucket]++] = segment);
		}
	}

	/** Visits every bucket a segment touches, by walking its bounding box. */
	private void forEachBucket(final int segment, final IntConsumer visit) {
		Segment piece = segments[segment];
		int minBX = bucketIndex(Math.min(piece.x0, piece.x1) - originX);
		int maxBX = bucketIndex(Math.max(piece.x0, piece.x1) - originX);
		int minBZ = bucketIndex(Math.min(piece.z0, piece.z1) - originZ);
		int maxBZ = bucketIndex(Math.max(piece.z0, piece.z1) - originZ);

		for (int bz = minBZ; bz <= maxBZ; bz++) {
			for (int bx = minBX; bx <= maxBX; bx++) {
				visit.accept(bz * bucketsAcross + bx);
			}
		}
	}

	private int bucketIndex(final double offset) {
		return Math.max(0, Math.min(bucketsAcross - 1, (int) Math.floor(offset / bucketSize)));
	}

	/**
	 * Offers the channels near a point into a result the caller owns.
	 *
	 * <p><b>Widened until the answer is certain, not until something is found.</b> Stopping
	 * when the covered radius exceeds the distance found makes the result independent of
	 * where the bucket lines happen to fall. A fixed ring would instead draw rectangles: a
	 * column near its edge would miss a channel that a column a few blocks away can see.
	 *
	 * <p>Beyond half the target spacing the second distance no longer moves the hillslope,
	 * which saturates at 1, so the search never needs to reach further than that.
	 */
	void offerNear(final double worldX, final double worldZ, final NearestChannel out) {
		int bx = bucketIndex(worldX - originX);
		int bz = bucketIndex(worldZ - originZ);

		for (int radius = 1; ; radius++) {
			search(worldX, worldZ, bx, bz, radius, out);

			if (Math.min(out.distance2, out.fallbackHalfSpacing())
					<= covered(worldX, worldZ, bx, bz, radius)) {
				return;
			}
		}
	}

	/**
	 * How far from a point the searched bucket block reaches on its nearest side.
	 *
	 * <p>Anything closer than this has certainly been seen.
	 */
	private double covered(
			final double worldX, final double worldZ,
			final int bx, final int bz, final int radius) {
		double west = worldX - (originX + (bx - radius) * bucketSize);
		double east = originX + (bx + radius + 1) * bucketSize - worldX;
		double north = worldZ - (originZ + (bz - radius) * bucketSize);
		double south = originZ + (bz + radius + 1) * bucketSize - worldZ;

		return Math.min(Math.min(west, east), Math.min(north, south));
	}

	private void search(
			final double worldX, final double worldZ,
			final int bx, final int bz, final int radius, final NearestChannel out) {
		for (int dz = -radius; dz <= radius; dz++) {
			int cz = bz + dz;

			if (cz < 0 || cz >= bucketsAcross) {
				continue;
			}

			for (int dx = -radius; dx <= radius; dx++) {
				int cx = bx + dx;

				if (cx < 0 || cx >= bucketsAcross) {
					continue;
				}

				for (int s : buckets[cz * bucketsAcross + cx]) {
					consider(worldX, worldZ, segments[s], out);
				}
			}
		}
	}

	private static void consider(
			final double worldX, final double worldZ, final Segment piece,
			final NearestChannel out) {
		double dx = piece.x1 - piece.x0;
		double dz = piece.z1 - piece.z0;
		double lengthSquared = dx * dx + dz * dz;

		double t = lengthSquared <= 0.0
				? 0.0
				: Math.max(0.0, Math.min(1.0,
						((worldX - piece.x0) * dx + (worldZ - piece.z0) * dz) / lengthSquared));

		out.offer(
				Math.hypot(worldX - (piece.x0 + dx * t), worldZ - (piece.z0 + dz * t)),
				piece.stream, piece.e0 + (piece.e1 - piece.e0) * t,
				piece.discharge, piece.order);
	}
}
