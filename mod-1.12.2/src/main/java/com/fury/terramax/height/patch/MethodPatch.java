// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Replaces numbers or calls in one method with calls to a {@link Hook}. Each replacement says how
 * often what it replaces occurs, so a method that is not the known one stops the game instead of
 * ending up half changed.
 */
final class MethodPatch implements ClassPatch {
	private interface Replacement {
		void find(ClassNode node, MethodNode method);

		void replace(MethodNode method);
	}

	private final Name name;
	private final String descriptor;
	private final List<Replacement> replacements = new ArrayList<>();

	MethodPatch(Name name, String descriptor) {
		this.name = name;
		this.descriptor = descriptor;
	}

	/** Replaces a number that occurs once. */
	MethodPatch number(Number number, Hook hook, Argument argument) {
		return number(number, 1, hook, argument, 0);
	}

	/**
	 * @param occurrences how often the number stands in the method
	 * @param replaced which of them to replace, counted from 0
	 */
	MethodPatch number(Number number, int occurrences, Hook hook, Argument argument, int... replaced) {
		return replace(insn -> number.equals(numberIn(insn)), number, occurrences, hook, argument, replaced);
	}

	/** Hands what a call was made on to the hook instead, with one more argument. */
	MethodPatch call(String owner, Name method, String methodDescriptor, int occurrences, Hook hook,
			Argument argument) {
		int[] all = new int[occurrences];
		for (int i = 0; i < occurrences; i++) {
			all[i] = i;
		}
		return replace(insn -> insn instanceof MethodInsnNode
				&& ((MethodInsnNode) insn).owner.equals(owner)
				&& ((MethodInsnNode) insn).desc.equals(methodDescriptor)
				&& method.matches(((MethodInsnNode) insn).name), method, occurrences, hook, argument, all);
	}

	private MethodPatch replace(Predicate<AbstractInsnNode> wanted, Object what, int occurrences, Hook hook,
			Argument argument, int... replaced) {
		replacements.add(new Replacement() {
			private final List<AbstractInsnNode> targets = new ArrayList<>();
			private final List<InsnList> arguments = new ArrayList<>();

			@Override
			public void find(ClassNode node, MethodNode method) {
				List<AbstractInsnNode> found = new ArrayList<>();
				for (AbstractInsnNode insn : method.instructions.toArray()) {
					if (wanted.test(insn)) {
						found.add(insn);
					}
				}
				if (found.size() != occurrences) {
					throw new IllegalStateException(what + " occurs " + found.size() + " times, not " + occurrences);
				}
				for (int index : replaced) {
					targets.add(found.get(index));
					arguments.add(argument.load(node, found.get(index)));
				}
			}

			@Override
			public void replace(MethodNode method) {
				for (int i = 0; i < targets.size(); i++) {
					AbstractInsnNode target = targets.get(i);
					method.instructions.insertBefore(target, arguments.get(i));
					method.instructions.set(target, hook.call());
				}
			}
		});
		return this;
	}

	@Override
	public void apply(ClassNode node) {
		try {
			MethodNode method = node.methods.stream()
					.filter(candidate -> name.matches(candidate.name) && candidate.desc.equals(descriptor))
					.findFirst()
					.orElseThrow(() -> new IllegalStateException("the method is missing"));
			// All are found before any is replaced, so one replacement can't shift the count of the next.
			replacements.forEach(replacement -> replacement.find(node, method));
			replacements.forEach(replacement -> replacement.replace(method));
		} catch (IllegalStateException e) {
			throw new IllegalStateException("Terramax can't make worlds taller, because " + node.name + "." + name
					+ " is not as it should be, maybe through another mod: " + e.getMessage(), e);
		}
	}

	private static Number numberIn(AbstractInsnNode insn) {
		if (insn.getOpcode() == Opcodes.SIPUSH || insn.getOpcode() == Opcodes.BIPUSH) {
			return ((IntInsnNode) insn).operand;
		}
		Object constant = insn instanceof LdcInsnNode ? ((LdcInsnNode) insn).cst : null;
		return constant instanceof Number ? (Number) constant : null;
	}
}
