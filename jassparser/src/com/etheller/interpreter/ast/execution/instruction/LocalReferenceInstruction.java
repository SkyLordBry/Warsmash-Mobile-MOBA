package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.warsmash.util.Log;

public class LocalReferenceInstruction implements JassInstruction {
	private final int localId;

	public LocalReferenceInstruction(final int localId) {
		this.localId = localId;
	}

	@Override
	public void run(final JassThread thread) {
		if (thread.stackFrame.isUninitialized(this.localId)) {
			// The original game silently stops a thread that reads a variable with no value; the game goes on.
			if (thread.globalScope.shouldWarnUnsetLocal()) {
				Log.error("JASS thread stopped: read of a local that was never set (further occurrences suppressed)");
			}
			thread.halt();
			return;
		}
		thread.stackFrame.push(thread.stackFrame.contents.get(this.localId));
	}

	@Override
	public int opCost() {
		return 1;
	}
}
