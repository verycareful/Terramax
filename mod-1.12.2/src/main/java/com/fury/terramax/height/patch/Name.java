// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

/** What a field or method of the game is called: in a shipped game, and in a development one. */
final class Name {
	private final String shipped;
	private final String development;

	private Name(String shipped, String development) {
		this.shipped = shipped;
		this.development = development;
	}

	static Name of(String shipped, String development) {
		return new Name(shipped, development);
	}

	/** For what Forge adds, which has one name everywhere. */
	static Name of(String everywhere) {
		return new Name(everywhere, everywhere);
	}

	boolean matches(String name) {
		return name.equals(shipped) || name.equals(development);
	}

	@Override
	public String toString() {
		return development;
	}
}
