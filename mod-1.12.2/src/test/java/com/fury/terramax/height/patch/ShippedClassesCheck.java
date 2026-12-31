// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.util.CheckClassAdapter;

/**
 * Applies every patch to the classes that players run. They come from another compiler than the ones
 * in a development game and have other names, so a patch that fits there may still miss here.
 */
public final class ShippedClassesCheck {
	private ShippedClassesCheck() {
	}

	/** @param args the game's jar with Forge's changes, and the file that names what is in it */
	public static void main(String[] args) throws IOException {
		HeightTransformer transformer = new HeightTransformer();
		Map<String, List<ClassPatch>> byClass = new TreeMap<>(HeightPatches.byClass());
		int patches = 0;
		try (ShippedGame game = new ShippedGame(new File(args[0]), new File(args[1]))) {
			for (Map.Entry<String, List<ClassPatch>> entry : byClass.entrySet()) {
				String name = entry.getKey();
				byte[] patched = transformer.transform(name, name, game.read(name.replace('.', '/')));
				// Follows every value through every method, without loading a class.
				new ClassReader(patched).accept(new CheckClassAdapter(new ClassWriter(0), true), ClassReader.EXPAND_FRAMES);
				patches += entry.getValue().size();
			}
		}
		System.out.println("ok: " + patches + " patches fit " + byClass.size() + " classes of the shipped game");
	}
}
