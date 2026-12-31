// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.util.CheckClassAdapter;

/**
 * Applies every patch to the classes that players run. They come from another compiler than the ones
 * in a development game and have other names, so a patch that fits there may still miss here.
 */
public final class ShippedClassesCheck {
	private static final String OURS = "com/fury/terramax/";
	private static final String SIDE_ONLY = "Lnet/minecraftforge/fml/relauncher/SideOnly;";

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
				byte[] original = game.read(name.replace('.', '/'));
				verify(transformer.transform(name, name, original));
				if (!isClientOnly(read(original).visibleAnnotations)) {
					verify(transformer.transform(name, name, asOnServer(original, entry.getValue())));
				}
				patches += entry.getValue().size();
			}
		}
		System.out.println("ok: " + patches + " patches fit " + byClass.size() + " classes of the shipped game");
	}

	/** Follows every value through every method, without loading a class, and looks for what is called. */
	private static void verify(byte[] patched) throws IOException {
		new ClassReader(patched).accept(new CheckClassAdapter(new ClassWriter(0), true), ClassReader.EXPAND_FRAMES);
		for (MethodNode method : read(patched).methods) {
			for (AbstractInsnNode insn : method.instructions.toArray()) {
				if (insn.getOpcode() == Opcodes.INVOKESTATIC && ((MethodInsnNode) insn).owner.startsWith(OURS)) {
					verifyExists((MethodInsnNode) insn);
				}
			}
		}
	}

	private static void verifyExists(MethodInsnNode call) throws IOException {
		int open = Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC;
		try (InputStream code = ShippedClassesCheck.class.getResourceAsStream("/" + call.owner + ".class")) {
			ClassNode owner = new ClassNode();
			new ClassReader(code).accept(owner, ClassReader.SKIP_CODE);
			if (owner.methods.stream().noneMatch(method -> method.name.equals(call.name)
					&& method.desc.equals(call.desc) && (method.access & open) == open)) {
				throw new AssertionError("a patch calls " + call.owner + "." + call.name + call.desc + ", which isn't there");
			}
		}
	}

	/** Without what the game's server doesn't have. A patch for such a method has to say so. */
	private static byte[] asOnServer(byte[] original, List<ClassPatch> patches) {
		ClassNode node = read(original);
		for (ClassPatch patch : patches) {
			if (patch instanceof MethodPatch) {
				MethodPatch method = (MethodPatch) patch;
				boolean clientOnly = isClientOnly(method.in(node)
						.orElseThrow(() -> new AssertionError("a method of " + node.name + " is missing")).visibleAnnotations);
				if (clientOnly != method.isClientOnly()) {
					throw new AssertionError("a patch of " + node.name + " is wrong about the server: " + method);
				}
			}
		}
		node.methods.removeIf(method -> isClientOnly(method.visibleAnnotations));
		ClassWriter writer = new ClassWriter(0);
		node.accept(writer);
		return writer.toByteArray();
	}

	private static ClassNode read(byte[] code) {
		ClassNode node = new ClassNode();
		new ClassReader(code).accept(node, 0);
		return node;
	}

	private static boolean isClientOnly(List<AnnotationNode> annotations) {
		if (annotations != null) {
			for (AnnotationNode annotation : annotations) {
				if (annotation.desc.equals(SIDE_ONLY)) {
					return ((String[]) annotation.values.get(1))[1].equals("CLIENT");
				}
			}
		}
		return false;
	}
}
