// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.client.loading;

import com.fury.terramax.core.watch.LandWatch;
import com.fury.terramax.core.world.TerramaxWorld;

import java.util.Locale;
import java.util.Optional;

import net.minecraft.client.multiplayer.LevelLoadTracker;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.progress.ChunkLoadStatusView;
import net.minecraft.world.level.chunk.status.ChunkStatus;

import org.jspecify.annotations.Nullable;

/**
 * Which step loading is at, and how far the bar is.
 *
 * <p>A step is only named once it has lasted a moment, and stays a while, so that the lines can be
 * read where steps take turns. The bar never goes back.
 */
final class LoadProgress {
	/** Chunks on each side of the start that the game waits for. */
	static final int CHUNK_RADIUS = 3;

	private static final int CHUNKS_ACROSS = 2 * CHUNK_RADIUS + 1;
	private static final int CHUNKS = CHUNKS_ACROSS * CHUNKS_ACROSS;

	/** Share of the time that goes into land in a new world, and in one whose land is on disk. */
	private static final double LAND_SHARE_NEW = 0.9;
	private static final double LAND_SHARE_KNOWN = 0.3;

	/** Share of the bar left for the last step, which cannot be measured. */
	private static final double LAST_SHARE = 0.02;

	/** Milliseconds a step has to last to be named, and that a named one stays at least. */
	private static final long SETTLED_MILLIS = 700L;
	private static final long NAMED_MILLIS = 1_500L;

	/** How far the bar creeps on between two reports, and the seconds it takes for most of that. */
	private static final double CREEP = 0.03;
	private static final double CREEP_SECONDS = 15.0;

	/** Seconds in which the bar comes most of the way to where it should be. */
	private static final double FOLLOW_SECONDS = 0.4;

	private static final double MILLIS_PER_SECOND = 1_000.0;

	private static final LoadStep[] CHUNK_STEPS = {LoadStep.BIOMES, LoadStep.ROCK, LoadStep.PLANTS, LoadStep.LIGHT};

	private State named;
	private long namedSince;
	private LoadStep waiting;
	private long waitingSince;

	private double reported;
	private long reportedAt;
	private double bar;
	private long last;

	/**
	 * @param unit what is counted, as the language file calls it
	 * @param part how many of them, 0 of 0 for none
	 */
	private record State(LoadStep step, String unit, int part, int of) {
		static State of(final LoadStep step) {
			return new State(step, "", 0, 0);
		}
	}

	/** @param now milliseconds on a clock that keeps running */
	LoadProgress(final long now) {
		this(now, LoadStep.OPEN);
	}

	/** @param first the step to name until another is known */
	LoadProgress(final long now, final LoadStep first) {
		this.named = State.of(first);
		this.waiting = first;
		this.namedSince = now;
		this.waitingSince = now;
		this.reportedAt = now;
		this.last = now;
	}

	LoadStep step() {
		return named.step();
	}

	/** What is being done, with the piece it is at. */
	Component work() {
		return named.of() == 0 ? named.step().work()
				: Component.translatable("terramax.loading.count." + named.unit(),
						named.step().work(), named.part(), named.of());
	}

	/** Share of the bar that is full. */
	double bar() {
		return bar;
	}

	/** Whether chunks are being made around the start, going by the step named. */
	boolean isAtChunks() {
		return named.step().compareTo(LoadStep.BIOMES) >= 0;
	}

	void update(final long now, final LevelLoadTracker tracker) {
		Optional<TerramaxWorld> world = LandInMaking.world();
		Optional<LandWatch.Now> land = world.flatMap(there -> there.watch().now());
		double landShare = world.flatMap(there -> there.watch().lookedAt()).isPresent()
				? LAND_SHARE_NEW : LAND_SHARE_KNOWN;

		if (land.isPresent()) {
			readLand(land.get(), landShare, now);
		} else {
			readChunks(tracker, landShare, now);
		}

		follow(now);
	}

	/** For a wait that is over once the land is there. */
	void updateLand(final long now, final Optional<LandWatch.Now> land) {
		land.ifPresent(at -> readLand(at, 1.0 - LAST_SHARE, now));
		follow(now);
	}

	private void readLand(final LandWatch.Now at, final double landShare, final long now) {
		name(new State(LoadStep.of(at.step()), at.unit().name().toLowerCase(Locale.ROOT), at.part(),
				at.of()), now);
		report(landShare * at.done(), now);
	}

	private void readChunks(final LevelLoadTracker tracker, final double landShare, final long now) {
		LoadFocus focus = ((LoadFocus.Holder) tracker).terramax$focus();
		ChunkLoadStatusView chunks = tracker.statusView();

		if (focus == null || chunks == null) {
			// A server only lets a player in once its own chunks are there.
			name(State.of(tracker.statusView() == null ? LoadStep.STAND : LoadStep.OPEN), now);
			return;
		}

		State at = null;
		double all = 0.0;

		for (LoadStep step : CHUNK_STEPS) {
			int made = made(chunks, step.chunkStatus());
			all += (double) made / CHUNKS / CHUNK_STEPS.length;

			if (at == null && made < CHUNKS) {
				at = new State(step, "chunk", made, CHUNKS);
			}
		}

		name(at == null ? State.of(LoadStep.STAND) : at, now);
		report(landShare + (1.0 - LAST_SHARE - landShare) * all, now);
	}

	private static int made(final ChunkLoadStatusView chunks, final @Nullable ChunkStatus wanted) {
		int made = 0;

		for (int c = 0; c < CHUNKS; c++) {
			if (hasReached(chunks, c % CHUNKS_ACROSS - CHUNK_RADIUS, c / CHUNKS_ACROSS - CHUNK_RADIUS, wanted)) {
				made++;
			}
		}

		return made;
	}

	/** Whether a chunk so many chunks from the start has come this far. */
	static boolean hasReached(
			final ChunkLoadStatusView chunks, final int east, final int south, final @Nullable ChunkStatus wanted) {
		ChunkStatus status = chunks.get(chunks.radius() + east, chunks.radius() + south);

		return status != null && wanted != null && status.isOrAfter(wanted);
	}

	private void name(final State state, final long now) {
		if (state.step() != waiting) {
			waiting = state.step();
			waitingSince = now;
		}

		if (state.step() == named.step()
				|| now - waitingSince >= SETTLED_MILLIS && now - namedSince >= NAMED_MILLIS) {
			namedSince = state.step() == named.step() ? namedSince : now;
			named = state;
		}
	}

	private void report(final double share, final long now) {
		if (share > reported) {
			reported = share;
			reportedAt = now;
		}
	}

	private void follow(final long now) {
		double waited = (now - reportedAt) / MILLIS_PER_SECOND;
		double goal = Math.min(1.0 - LAST_SHARE,
				reported + CREEP * (1.0 - Math.exp(-waited / CREEP_SECONDS)));
		double seconds = (now - last) / MILLIS_PER_SECOND;
		bar = Math.max(bar, bar + (goal - bar) * (1.0 - Math.exp(-seconds / FOLLOW_SECONDS)));
		last = now;
	}
}
