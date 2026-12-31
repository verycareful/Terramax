// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.world;

import com.fury.terramax.core.erosion.ErodedWindow;
import com.fury.terramax.core.fluvial.RiverArea;
import com.fury.terramax.core.util.SolvedFiles;

/** Everything solved for one world that is kept in files. */
public record WorldFiles(
		SolvedFiles<ErodedWindow> ground, SolvedFiles<RiverArea> rivers) implements AutoCloseable {
	/** Waits for files being written. Nothing is written afterwards. */
	@Override
	public void close() {
		ground.close();
		rivers.close();
	}
}
