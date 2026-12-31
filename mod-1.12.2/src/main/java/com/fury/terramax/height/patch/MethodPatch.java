// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (c) 2026 Sricharan Suresh (github.com/verycareful)

package com.fury.terramax.height.patch;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.IntStream;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.IntInsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Has one method call a {@link Hook}: in place of a number or a call, after a call, or at its start.
 * Each change says how often what it looks for occurs, so a method that is not the known one stops
 * the game instead of ending up half changed.
 */
final class MethodPatch implements ClassPatch {
	/** Finds its place first and changes it later, so that no change shifts the count of the next. */
	private interface Change {
		Runnable prepare(ClassNode node, MethodNode method);
	}

	private final Name name;
	private final String descriptor;
	private final List<Change> changes = new ArrayList<>();
	private boolean clientOnly;

	MethodPatch(Name name, String descriptor) {
		this.name = name;
		this.descriptor = descriptor;
	}

	/** The game's server doesn't have this method, so it may be missing. */
	MethodPatch clientOnly() {
		clientOnly = true;
		return this;
	}

	boolean isClientOnly() {
		return clientOnly;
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

	/** Hands what a call was made on and with to the hook instead, with more arguments behind it. */
	MethodPatch call(Call call, int occurrences, Hook hook, Argument argument) {
		return replace(call, call, occurrences, hook, argument, IntStream.range(0, occurrences).toArray());
	}

	/** Hands the two numbers of a left shift to the hook instead, with more arguments behind them. */
	MethodPatch leftShift(int occurrences, Hook hook, Argument argument, int... replaced) {
		return replace(insn -> insn.getOpcode() == Opcodes.ISHL, "a left shift", occurrences, hook, argument, replaced);
	}

	private MethodPatch replace(Predicate<AbstractInsnNode> wanted, Object what, int occurrences, Hook hook,
			Argument argument, int... replaced) {
		return change(wanted, what, occurrences, argument, replaced, (method, target, arguments) -> {
			method.instructions.insertBefore(target, arguments);
			method.instructions.set(target, hook.call());
		});
	}

	/** Changes the last thing a call is made with. */
	MethodPatch lastArgument(Call call, Hook hook, Argument argument) {
		return change(call, call, 1, argument, new int[] {0}, (method, target, arguments) -> {
			arguments.add(hook.call());
			method.instructions.insertBefore(target, arguments);
		});
	}

	/** Changes what a call returns. */
	MethodPatch result(Call call, int occurrences, Hook hook, Argument argument, int changed) {
		return change(call, call, occurrences, argument, new int[] {changed}, (method, target, arguments) -> {
			arguments.add(hook.call());
			method.instructions.insert(target, arguments);
		});
	}

	private interface Edit {
		void make(MethodNode method, AbstractInsnNode target, InsnList arguments);
	}

	private MethodPatch change(Predicate<AbstractInsnNode> wanted, Object what, int occurrences, Argument argument,
			int[] changed, Edit edit) {
		changes.add((node, method) -> {
			List<AbstractInsnNode> found = new ArrayList<>();
			for (AbstractInsnNode insn : method.instructions.toArray()) {
				if (wanted.test(insn)) {
					found.add(insn);
				}
			}
			if (found.size() != occurrences) {
				throw new IllegalStateException(what + " occurs " + found.size() + " times, not " + occurrences);
			}
			List<Runnable> edits = new ArrayList<>();
			for (int index : changed) {
				AbstractInsnNode target = found.get(index);
				InsnList arguments = argument.load(node, target);
				edits.add(() -> edit.make(method, target, arguments));
			}
			return () -> edits.forEach(Runnable::run);
		});
		return this;
	}

	/** Calls the hook before anything else. */
	MethodPatch first(Hook hook, Argument argument) {
		return atStart(argument, start -> start.add(hook.call()));
	}

	/**
	 * Lets the hook change what the method was called with, before anything else.
	 *
	 * @param store the instruction that puts a value of that type into a variable
	 */
	MethodPatch firstInto(int store, int index, Hook hook, Argument argument) {
		return atStart(argument, start -> {
			start.add(hook.call());
			start.add(new VarInsnNode(store, index));
		});
	}

	/** Leaves a method that returns nothing, if the hook says so. */
	MethodPatch leaveIf(Hook hook, Argument argument) {
		return atStart(argument, start -> {
			LabelNode goOn = new LabelNode();
			start.add(hook.call());
			start.add(new JumpInsnNode(Opcodes.IFEQ, goOn));
			start.add(new InsnNode(Opcodes.RETURN));
			start.add(goOn);
			// At the start a method has no variables but its arguments.
			start.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
		});
	}

	private interface Start {
		void addTo(InsnList start);
	}

	private MethodPatch atStart(Argument argument, Start rest) {
		changes.add((node, method) -> {
			InsnList start = argument.load(node, method.instructions.getFirst());
			rest.addTo(start);
			return () -> method.instructions.insert(start);
		});
		return this;
	}

	@Override
	public void apply(ClassNode node) {
		try {
			Optional<MethodNode> method = in(node);
			if (!method.isPresent() && clientOnly) {
				return;
			}
			MethodNode found = method.orElseThrow(() -> new IllegalStateException("the method is missing"));
			List<Runnable> prepared = new ArrayList<>();
			changes.forEach(change -> prepared.add(change.prepare(node, found)));
			// From the last, because each one at the start goes before those that are there.
			for (int i = prepared.size() - 1; i >= 0; i--) {
				prepared.get(i).run();
			}
		} catch (IllegalStateException e) {
			throw new IllegalStateException("Terramax can't make worlds taller, because " + node.name + "." + name
					+ " is not as it should be, maybe through another mod: " + e.getMessage(), e);
		}
	}

	@Override
	public String toString() {
		return name + descriptor;
	}

	Optional<MethodNode> in(ClassNode node) {
		return node.methods.stream()
				.filter(candidate -> name.matches(candidate.name) && candidate.desc.equals(descriptor))
				.findFirst();
	}

	private static Number numberIn(AbstractInsnNode insn) {
		if (insn.getOpcode() == Opcodes.SIPUSH || insn.getOpcode() == Opcodes.BIPUSH) {
			return ((IntInsnNode) insn).operand;
		}
		Object constant = insn instanceof LdcInsnNode ? ((LdcInsnNode) insn).cst : null;
		return constant instanceof Number ? (Number) constant : null;
	}

	/** A call of one of the game's methods. */
	static final class Call implements Predicate<AbstractInsnNode> {
		private final String owner;
		private final Name name;
		private final String descriptor;

		/** @param owner the full name of the class, with slashes */
		Call(String owner, Name name, String descriptor) {
			this.owner = owner;
			this.name = name;
			this.descriptor = descriptor;
		}

		@Override
		public boolean test(AbstractInsnNode insn) {
			return insn instanceof MethodInsnNode && ((MethodInsnNode) insn).owner.equals(owner)
					&& ((MethodInsnNode) insn).desc.equals(descriptor) && name.matches(((MethodInsnNode) insn).name);
		}

		@Override
		public String toString() {
			return "a call of " + name;
		}
	}
}
