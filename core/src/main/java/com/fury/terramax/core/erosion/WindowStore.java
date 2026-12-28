package com.fury.terramax.core.erosion;

import java.util.Optional;

/**
 * Keeps solved windows for later, across restarts.
 *
 * <p>Only a saving of time: a window read back equals the one a new solve would give, so
 * a store may lose anything at any moment. It must never hand over a window of other ground.
 */
public interface WindowStore {
	/** Keeps nothing. */
	WindowStore NONE = new WindowStore() {
		@Override
		public Optional<ErodedWindow> load(final long indexX, final long indexZ) {
			return Optional.empty();
		}

		@Override
		public boolean has(final long indexX, final long indexZ) {
			return false;
		}

		@Override
		public void save(final long indexX, final long indexZ, final ErodedWindow window) {
		}
	};

	/** The window of this number, or empty if it has to be solved. */
	Optional<ErodedWindow> load(long indexX, long indexZ);

	/** Whether {@link #load} is likely to find the window. Reads nothing. */
	boolean has(long indexX, long indexZ);

	void save(long indexX, long indexZ, ErodedWindow window);
}
