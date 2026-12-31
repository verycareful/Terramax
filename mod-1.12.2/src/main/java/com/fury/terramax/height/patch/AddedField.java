// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Gives a class a field, and an interface of ours whose methods read and set it. */
final class AddedField implements ClassPatch {
	private final String interfaceName;
	private final String name;
	private final Type type;

	/** @param name of the field, and of both methods that the interface has for it */
	AddedField(String interfaceName, String name, String descriptor) {
		this.interfaceName = interfaceName;
		this.name = name;
		this.type = Type.getType(descriptor);
	}

	@Override
	public void apply(ClassNode node) {
		String descriptor = type.getDescriptor();
		node.interfaces.add(interfaceName);
		node.fields.add(new FieldNode(Opcodes.ACC_PRIVATE, name, descriptor, null, null));

		MethodNode getter = method("()" + descriptor);
		getter.instructions.add(new VarInsnNode(Opcodes.ALOAD, Argument.THIS_INDEX));
		getter.instructions.add(new FieldInsnNode(Opcodes.GETFIELD, node.name, name, descriptor));
		getter.instructions.add(new InsnNode(type.getOpcode(Opcodes.IRETURN)));
		node.methods.add(getter);

		MethodNode setter = method("(" + descriptor + ")V");
		setter.instructions.add(new VarInsnNode(Opcodes.ALOAD, Argument.THIS_INDEX));
		setter.instructions.add(new VarInsnNode(type.getOpcode(Opcodes.ILOAD), Argument.THIS_INDEX + 1));
		setter.instructions.add(new FieldInsnNode(Opcodes.PUTFIELD, node.name, name, descriptor));
		setter.instructions.add(new InsnNode(Opcodes.RETURN));
		node.methods.add(setter);
	}

	private MethodNode method(String descriptor) {
		return new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL, name, descriptor, null, null);
	}
}
