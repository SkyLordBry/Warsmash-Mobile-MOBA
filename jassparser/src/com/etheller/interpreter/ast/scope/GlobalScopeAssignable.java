package com.etheller.interpreter.ast.scope;

import java.util.ArrayList;
import java.util.List;

import com.etheller.interpreter.ast.Assignable;
import com.etheller.interpreter.ast.scope.variableevent.VariableEvent;
import com.etheller.interpreter.ast.value.JassType;
import com.etheller.interpreter.ast.value.JassValue;
import com.etheller.interpreter.ast.value.visitor.RealJassValueVisitor;

public class GlobalScopeAssignable extends Assignable {
	private final List<VariableEvent> variableEvents = new ArrayList<>();
	private final GlobalScope globalScope;
	private boolean uninitialized;

	public GlobalScopeAssignable(final JassType type, final GlobalScope globalScope) {
		super(type);
		this.globalScope = globalScope;
	}

	@Override
	public void setValue(final JassValue value) {
		this.uninitialized = false;
		final JassValue prevValue = getValue();
		super.setValue(value);
		if (!this.variableEvents.isEmpty()) {
			final Double prevReal = prevValue.visit(RealJassValueVisitor.getInstance());
			final Double newReal = value.visit(RealJassValueVisitor.getInstance());
			for (final VariableEvent variableEvent : this.variableEvents) {
				if (!variableEvent.isMatching(prevReal.doubleValue())
						&& variableEvent.isMatching(newReal.doubleValue())) {
					variableEvent.fire(this.globalScope);
				}
			}
		}
	}

	/** A variable declared without a value: the original game stops a thread that reads it before it was set. */
	public void markUninitialized() {
		this.uninitialized = true;
	}

	/** Holds its value as if set, without the change events a set fires. */
	public void markSet() {
		this.uninitialized = false;
	}

	public boolean isUninitialized() {
		return this.uninitialized;
	}

	public void add(final VariableEvent variableEvent) {
		this.variableEvents.add(variableEvent);
	}

	public void remove(final VariableEvent variableEvent) {
		this.variableEvents.remove(variableEvent);
	}

}
