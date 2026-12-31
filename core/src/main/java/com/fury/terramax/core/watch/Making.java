// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.watch;

import java.util.Optional;
import java.util.function.Supplier;

/** How far one piece of land is. Written by the thread that makes it, read by any. */
public final class Making {
	/** Nanoseconds between two copies of the heights, and how many times longer than taking one. */
	private static final long COPY_EVERY = 300_000_000L;
	private static final long COPY_SHARE = 100L;

	private final LandWatch.Place centre;
	private volatile State state = new State(LandStep.RIVERS, 0.0);
	private volatile boolean started;
	private volatile boolean finished;
	private volatile Relief relief;

	/** Gives the finished heights, until somebody has asked for them. Guarded by this. */
	private Supplier<Relief> last;
	private long nextCopy = Long.MIN_VALUE;

	/** Both at once, or a reader could pair a new step with the share of the old one. */
	private record State(LandStep step, double done) {
	}

	Making(final LandWatch.Place centre) {
		this.centre = centre;
	}

	public LandWatch.Place centre() {
		return centre;
	}

	public LandStep step() {
		return state.step();
	}

	/** Share of the step that is done. */
	public double done() {
		return state.done();
	}

	/** Share of all its steps that is done, by the time they take. */
	double share() {
		if (finished) {
			return 1.0;
		}

		State now = state;

		return started ? now.step().from() + (now.step().until() - now.step().from()) * now.done() : 0.0;
	}

	boolean isStarted() {
		return started;
	}

	public boolean isFinished() {
		return finished;
	}

	/** Whether there are heights to be seen. */
	public boolean hasShape() {
		return finished || relief != null;
	}

	/** The heights as they were a moment ago, or empty while there are none yet. */
	public synchronized Optional<Relief> relief() {
		if (last != null) {
			relief = last.get();
			last = null;
		}

		return Optional.ofNullable(relief);
	}

	/** @param done share of the step that is done */
	public void reach(final LandStep step, final double done) {
		started = true;
		state = new State(step, done);
	}

	/** Copies the heights if the last copy is old enough. Copying takes at most a hundredth of the time. */
	public void show(final Supplier<Relief> heights) {
		long before = System.nanoTime();

		if (nextCopy != Long.MIN_VALUE && before - nextCopy < 0L) {
			return;
		}

		relief = heights.get();
		long after = System.nanoTime();
		nextCopy = after + Math.max(COPY_EVERY, COPY_SHARE * (after - before));
	}

	/** The land is there. Its heights are read only once somebody wants to see them. */
	public synchronized void finish(final Supplier<Relief> heights) {
		last = heights;
		finished = true;
	}
}
