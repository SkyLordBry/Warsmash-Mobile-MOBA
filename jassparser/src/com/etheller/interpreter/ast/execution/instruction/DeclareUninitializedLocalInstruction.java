package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.value.JassValue;

public class DeclareUninitializedLocalInstruction implements JassInstruction {
	private final JassValue startingValue;

	public DeclareUninitializedLocalInstruction(final JassValue startingValue) {
		this.startingValue = startingValue;
	}

	@Override
	public void run(final JassThread thread) {
		thread.stackFrame.pushUninitialized(this.startingValue);
	}

	@Override
	public int opCost() {
		return 1;
	}
}
