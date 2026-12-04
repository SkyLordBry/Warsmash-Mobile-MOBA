package com.etheller.interpreter.ast.execution.instruction;

import com.etheller.interpreter.ast.execution.JassThread;
import com.etheller.interpreter.ast.util.JassProfiler;

public class BeginFunctionInstruction implements JassInstruction {
	private final int lineNo;
	private final String sourceFile;
	private final String name;
	private int opCost;
	/** Only sizes the frame; transient, so it is not part of what a saved game hashes of the function. */
	private transient int frameSlots;

	public BeginFunctionInstruction(final int lineNo, final String sourceFile, final String name) {
		this.lineNo = lineNo;
		this.sourceFile = sourceFile;
		this.name = name;
	}

	@Override
	public void run(final JassThread thread) {
		// This is a tomb stone instruction giving us function info for later maybe
		if (thread.stackFrame == null) {
			throw new IllegalStateException();
		}
		thread.stackFrame.functionNameMetaData = this;
		// Room for the locals and a few temporaries at once, instead of growing the frame step by step.
		thread.stackFrame.reserve(this.frameSlots + 8);
		if (JassProfiler.ENABLED) {
			JassProfiler.enterFunction(thread, this);
		}

//		final JassStackFrame jassStackFrame = new JassStackFrame();
//		jassStackFrame.functionNameMetaData = this.functionNameMetaData;
//		jassStackFrame.returnAddress = thread.stackFrame;
//		thread.stackFrame = jassStackFrame;
	}

	@Override
	public int opCost() {
		return this.opCost;
	}

	public void setOpCost(final int opCost) {
		this.opCost = opCost;
	}

	public void setFrameSlots(final int frameSlots) {
		this.frameSlots = frameSlots;
	}

	public int getLineNo() {
		return this.lineNo;
	}

	public String getSourceFile() {
		return this.sourceFile;
	}

	public String getName() {
		return this.name;
	}

	@Override
	public String toString() {
		return "BeginFunctionInstruction [lineNo=" + this.lineNo + ", sourceFile=" + this.sourceFile + ", name="
				+ this.name + "]";
	}

}
