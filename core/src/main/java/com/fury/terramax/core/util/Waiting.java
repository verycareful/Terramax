// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.util;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ForkJoinPool;

/** Waits for results without taking on other work meanwhile. */
public final class Waiting {
	private Waiting() {
	}

	/**
	 * The result of a future, as {@link CompletableFuture#join} gives it.
	 *
	 * <p>A pool's thread that calls {@code join} runs other tasks of the pool while it waits. Such a
	 * task can need the very result this thread is in the middle of working out, and would then wait
	 * for it for good.
	 */
	public static <T> T on(final CompletableFuture<T> future) {
		if (!future.isDone()) {
			CountDownLatch done = new CountDownLatch(1);
			future.whenComplete((result, failure) -> done.countDown());
			block(done);
		}

		return future.join();
	}

	/** Lets the pool put another thread to work in place of this one. */
	private static void block(final CountDownLatch done) {
		boolean interrupted = false;

		while (done.getCount() > 0) {
			try {
				ForkJoinPool.managedBlock(new ForkJoinPool.ManagedBlocker() {
					@Override
					public boolean block() throws InterruptedException {
						done.await();

						return true;
					}

					@Override
					public boolean isReleasable() {
						return done.getCount() == 0;
					}
				});
			} catch (InterruptedException e) {
				interrupted = true;
			}
		}

		if (interrupted) {
			Thread.currentThread().interrupt();
		}
	}
}
