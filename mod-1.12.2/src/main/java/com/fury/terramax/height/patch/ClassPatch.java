// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import org.objectweb.asm.tree.ClassNode;

/** One change to one class. */
interface ClassPatch {
	/** @throws IllegalStateException if the class is not as the patch expects it */
	void apply(ClassNode node);
}
