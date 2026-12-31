// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.core.geology;

/** How sandstone looks, which depends on the country it lies in and not on the bed. */
public enum SandstoneKind {
	/** Clean sand of low, open country. */
	LOWLAND,
	/** Grey and muddy, where a range or a volcano raises the ground. */
	MOUNTAIN,
	/** Stained by iron on the floor of a rift. */
	RIFT
}
