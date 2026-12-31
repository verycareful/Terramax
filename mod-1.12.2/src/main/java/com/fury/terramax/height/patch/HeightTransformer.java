// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import java.util.List;
import java.util.Map;

import net.minecraft.launchwrapper.IClassTransformer;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** Applies {@link HeightPatches} to each class as the game loads it. */
public final class HeightTransformer implements IClassTransformer {
	private final Map<String, List<ClassPatch>> patches = HeightPatches.byClass();

	@Override
	public byte[] transform(String name, String transformedName, byte[] original) {
		List<ClassPatch> wanted = patches.get(transformedName);
		if (wanted == null || original == null) {
			return original;
		}
		ClassNode node = new ClassNode();
		new ClassReader(original).accept(node, 0);
		for (ClassPatch patch : wanted) {
			patch.apply(node);
		}
		// No patch adds a jump, so the frames in the class stay right and only the stack can grow.
		ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
		node.accept(writer);
		return writer.toByteArray();
	}
}
