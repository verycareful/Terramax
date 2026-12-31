// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.VarInsnNode;

/** Puts on the stack what a {@link Hook} is called with. */
interface Argument {
	int THIS_INDEX = 0;

	Argument THIS = local(THIS_INDEX);

	/** For a hook that needs no more than what is on the stack already. */
	Argument NOTHING = (node, replaced) -> new InsnList();

	/**
	 * The object whose field was read just before the constant, as in {@code player.posY < 256}, where
	 * the player is a local variable whose number depends on the compiler.
	 */
	Argument OBJECT_JUST_READ = (node, constant) -> {
		AbstractInsnNode read = constant.getPrevious();
		AbstractInsnNode object = read == null ? null : read.getPrevious();
		if (read == null || read.getOpcode() != Opcodes.GETFIELD || object == null
				|| object.getOpcode() != Opcodes.ALOAD) {
			throw new IllegalStateException("no field of a local variable is read before the constant");
		}
		return single(new VarInsnNode(Opcodes.ALOAD, ((VarInsnNode) object).var));
	};

	InsnList load(ClassNode node, AbstractInsnNode replaced);

	static Argument local(int index) {
		return (node, replaced) -> single(new VarInsnNode(Opcodes.ALOAD, index));
	}

	/** A whole number or a truth value. */
	static Argument localNumber(int index) {
		return (node, replaced) -> single(new VarInsnNode(Opcodes.ILOAD, index));
	}

	static Argument all(Argument... arguments) {
		return (node, replaced) -> {
			InsnList list = new InsnList();
			for (Argument argument : arguments) {
				list.add(argument.load(node, replaced));
			}
			return list;
		};
	}

	/** A field of {@code this} that the class itself declares. */
	static Argument ownField(Name name) {
		return (node, replaced) -> {
			for (FieldNode field : node.fields) {
				if (name.matches(field.name)) {
					return read(node.name, field.name, field.desc);
				}
			}
			throw new IllegalStateException("field " + name + " is missing");
		};
	}

	/** A field of {@code this} that a parent class declares, found through where the class reads it. */
	static Argument inheritedField(Name name, String descriptor) {
		return (node, replaced) -> {
			AbstractInsnNode seen = node.methods.stream()
					.flatMap(method -> java.util.Arrays.stream(method.instructions.toArray()))
					.filter(insn -> insn.getOpcode() == Opcodes.GETFIELD
							&& ((FieldInsnNode) insn).owner.equals(node.name)
							&& ((FieldInsnNode) insn).desc.equals(descriptor)
							&& name.matches(((FieldInsnNode) insn).name))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException("field " + name + " is never read"));
			return read(node.name, ((FieldInsnNode) seen).name, descriptor);
		};
	}

	static InsnList read(String owner, String name, String descriptor) {
		InsnList list = single(new VarInsnNode(Opcodes.ALOAD, THIS_INDEX));
		list.add(new FieldInsnNode(Opcodes.GETFIELD, owner, name, descriptor));
		return list;
	}

	static InsnList single(AbstractInsnNode insn) {
		InsnList list = new InsnList();
		list.add(insn);
		return list;
	}
}
