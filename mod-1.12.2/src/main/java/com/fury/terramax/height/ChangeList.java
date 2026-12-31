// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

import it.unimi.dsi.fastutil.ints.IntSet;

/** What the patched {@code PlayerChunkMapEntry} implements, for {@link TallChanges}. */
public interface ChangeList {
	IntSet terramax$changes();

	void terramax$changes(IntSet changes);
}
