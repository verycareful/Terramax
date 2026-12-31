// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Gives {@code World} a field with its height, set before anything else in its constructor, and the
 * method of {@code TallWorld} that reads it.
 */
final class WorldHeightField implements ClassPatch {
	private static final String INTERFACE = "com/fury/terramax/height/TallWorld";
	private static final String FIELD = "terramax$height";
	private static final String FIELD_TYPE = "I";
	private static final String GETTER_TYPE = "()I";
	private static final String CONSTRUCTOR = "(Lnet/minecraft/world/storage/ISaveHandler;"
			+ "Lnet/minecraft/world/storage/WorldInfo;Lnet/minecraft/world/WorldProvider;"
			+ "Lnet/minecraft/profiler/Profiler;Z)V";
	private static final int INFO_INDEX = 2;
	private static final int PROVIDER_INDEX = 3;

	@Override
	public void apply(ClassNode node) {
		node.interfaces.add(INTERFACE);
		node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_FINAL, FIELD, FIELD_TYPE, null, null));

		MethodNode getter = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, FIELD, GETTER_TYPE, null, null);
		getter.instructions.add(new VarInsnNode(Opcodes.ALOAD, Argument.THIS_INDEX));
		getter.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, FIELD, FIELD_TYPE));
		getter.instructions.add(new InsnNode(Opcodes.IRETURN));
		node.methods.add(getter);

		InsnList set = new InsnList();
		set.add(new VarInsnNode(Opcodes.ALOAD, Argument.THIS_INDEX));
		set.add(new VarInsnNode(Opcodes.ALOAD, INFO_INDEX));
		set.add(new VarInsnNode(Opcodes.ALOAD, PROVIDER_INDEX));
		set.add(Hook.CHOOSE.call());
		set.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, FIELD, FIELD_TYPE));

		MethodNode constructor = onlyConstructor(node);
		constructor.instructions.insert(parentConstructor(node, constructor), set);
	}

	private static MethodNode onlyConstructor(ClassNode node) {
		MethodNode found = null;
		for (MethodNode method : node.methods) {
			if (method.name.equals("<init>")) {
				if (found != null || !method.desc.equals(CONSTRUCTOR)) {
					throw new IllegalStateException("Terramax can't make worlds taller, because " + node.name
							+ " has a constructor it doesn't know: " + method.desc);
				}
				found = method;
			}
		}
		return found;
	}

	private static AbstractInsnNode parentConstructor(ClassNode node, MethodNode constructor) {
		for (AbstractInsnNode insn : constructor.instructions.toArray()) {
			if (insn.getOpcode() == Opcodes.INVOKESPECIAL && ((MethodInsnNode) insn).owner.equals(node.superName)) {
				return insn;
			}
		}
		throw new IllegalStateException(node.name + " has a constructor that never calls its parent's");
	}
}
