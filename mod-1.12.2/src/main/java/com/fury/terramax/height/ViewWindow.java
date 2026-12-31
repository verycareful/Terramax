// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height;

/** What the patched {@code ViewFrustum} implements, for {@link TallView}. */
public interface ViewWindow {
	/** The lowest section that is drawn. */
	int terramax$lowest();

	void terramax$lowest(int section);
}
