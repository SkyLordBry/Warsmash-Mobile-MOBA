package com.etheller.interpreter.ast.function;

import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

import com.etheller.interpreter.ast.debug.JassException;
import com.etheller.interpreter.ast.scope.GlobalScope;
import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassSettings;
import com.etheller.interpreter.ast.value.HandleJassType;
import com.etheller.interpreter.ast.value.HandleJassValue;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.UnknownEnumHandle;
import com.etheller.interpreter.ast.value.visitor.JassTypeGettingValueVisitor;
import com.etheller.warsmash.util.Log;

public class NativeJassFunction {
	private final List<JassParameter> parameters;
	private final JassType returnType;
	private final String name;
	private final JassFunction implementation;
	private final AtomicBoolean reportedNullFailure = new AtomicBoolean();

	public NativeJassFunction(final List<JassParameter> parameters, final JassType returnType, final String name,
			final JassFunction impl) {
		this.parameters = parameters;
		this.returnType = returnType;
		this.name = name;
		this.implementation = impl;
	}

	public List<JassParameter> getParameters() {
		return this.parameters;
	}

	public JassType getReturnType() {
		return this.returnType;
	}

	public String getName() {
		return this.name;
	}

	public JassFunction getImplementation() {
		return this.implementation;
	}

	public final JassValue call(final List<JassValue> arguments, final GlobalScope globalScope,
			final TriggerExecutionScope triggerScope) {
		if (arguments.size() != this.parameters.size()) {
			throw new JassException(globalScope, "Invalid number of arguments passed to function: " + arguments.size()
					+ " != " + this.parameters.size(), null);
		}
		for (int i = 0; i < this.parameters.size(); i++) {
			final JassParameter parameter = this.parameters.get(i);
			JassValue argument = arguments.get(i);
			if ((argument == null) && hasNullValueType(parameter.getType())) {
				// An element of a handle array that was never written, or a null string, reads as a raw null; the
				// natives test for a null handle or string value, not for a missing value.
				argument = parameter.getType().getNullValue();
				try {
					arguments.set(i, argument);
				}
				catch (final UnsupportedOperationException e) {
					// A fixed list of arguments from Java: the native still reads this copy through the list.
					return callWithNullHandle(arguments, i, globalScope, triggerScope);
				}
			}
			if (!parameter.matchesType(argument)) {
				if ((parameter == null) || (argument == null)) {
					Log.warn(
							"We called some Jass function with incorrect argument types, and the types were null!!!");
					Log.warn("This is a temporary hack for tests and showcase programming solutions");
					return this.returnType.getNullValue();
				}
				Log.warn(
						parameter.getType() + " != " + argument.visit(JassTypeGettingValueVisitor.getInstance()));
				throw new JassException(globalScope,
						"Invalid type " + argument.visit(JassTypeGettingValueVisitor.getInstance()).getName()
								+ " for specified argument " + parameter.getType().getName(),
						null);
			}
		}
		if (!checkNativeExists()) {
			return this.returnType.getNullValue();
		}
		try {
			return this.implementation.call(arguments, globalScope, triggerScope);
		}
		catch (final NullPointerException | IndexOutOfBoundsException e) {
			if (!JassSettings.CONTINUE_EXECUTING_ON_ERROR) {
				throw e;
			}
			// The original's natives ignore a null handle or an index out of range; one that this engine does not
			// check must not end the whole script thread (a cinematic would stop halfway).
			if (this.reportedNullFailure.compareAndSet(false, true)) {
				Log.error("Native " + this.name
						+ " failed on a null value or an index out of range; ignored like the original:");
				Log.error(e);
			}
			return this.returnType.getNullValue();
		}
		catch (final ClassCastException e) {
			// Measured (1.29): a native given an enum value the game has no constant for reads
			// it as 0 or false and changes nothing.
			if (!hasUnknownEnum(arguments)) {
				if (!JassSettings.CONTINUE_EXECUTING_ON_ERROR || !hasHandle(arguments)) {
					throw e;
				}
				// A handle of another kind than the native reads (kept in an integer table and read back as the
				// wrong type) counts as none, so the script goes on.
				if (this.reportedNullFailure.compareAndSet(false, true)) {
					Log.error("Native " + this.name + " got a handle of the wrong kind; ignored:");
					Log.error(e);
				}
			}
			return this.returnType.getNullValue();
		}
	}

	private static boolean hasNullValueType(final JassType type) {
		return (type instanceof HandleJassType) || (type == JassType.STRING);
	}

	private JassValue callWithNullHandle(final List<JassValue> arguments, final int nullIndex,
			final GlobalScope globalScope, final TriggerExecutionScope triggerScope) {
		final List<JassValue> copy = new java.util.ArrayList<>(arguments);
		for (int i = nullIndex; i < copy.size(); i++) {
			if ((copy.get(i) == null) && hasNullValueType(this.parameters.get(i).getType())) {
				copy.set(i, this.parameters.get(i).getType().getNullValue());
			}
		}
		return call(copy, globalScope, triggerScope);
	}

	private static boolean hasHandle(final List<JassValue> arguments) {
		for (final JassValue argument : arguments) {
			if ((argument instanceof HandleJassValue) && (((HandleJassValue) argument).getJavaValue() != null)) {
				return true;
			}
		}
		return false;
	}

	private static boolean hasUnknownEnum(final List<JassValue> arguments) {
		for (final JassValue argument : arguments) {
			if ((argument instanceof HandleJassValue)
					&& (((HandleJassValue) argument).getJavaValue() instanceof UnknownEnumHandle)) {
				return true;
			}
		}
		return false;
	}

	private boolean checkNativeExists() {
		if (this.implementation == null) {
			Log.warn(
					"Call to native function that was declared but had no native implementation: " + this.name);
			return false;
//			throw new UnsupportedOperationException(
//					"Call to native function that was declared but had no native implementation: " + this.name);
		}
		return true;
	}
}
