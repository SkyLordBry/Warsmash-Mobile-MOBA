package com.etheller.interpreter.ast.execution;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.StringReader;
import java.util.Collections;

import org.junit.jupiter.api.Test;

import com.etheller.interpreter.ast.scope.TriggerExecutionScope;
import com.etheller.interpreter.ast.util.JassProgram;
import com.etheller.interpreter.ast.value.visitor.IntegerJassValueVisitor;

import net.warsmash.parsers.jass.SmashJassParser;

/**
 * A variable declared without a value stops the thread that reads it before it is set, as in the original game (1.29);
 * an array element nobody set reads as the type's empty value.
 */
class JassUninitializedReadTest {
	private static final String SCRIPT = String.join("\n", //
			"globals", //
			"    integer gInt", //
			"    string gStr", //
			"    boolean gBool", //
			"    integer array gArr", //
						"    integer stage = 0", //
			"    integer result = -1", //
			"endglobals", //
			"function ReadGlobalInt takes nothing returns nothing", //
			"    set stage = 1", //
			"    set result = gInt", //
			"    set stage = 2", //
			"endfunction", //
			"function ReadGlobalString takes nothing returns nothing", //
			"    local string s", //
			"    set stage = 1", //
			"    set s = \"a\" + gStr", //
			"    set stage = 2", //
			"endfunction", //
			"function ReadGlobalBoolean takes nothing returns nothing", //
			"    set stage = 1", //
			"    if gBool then", //
			"        set result = 1", //
			"    endif", //
			"    set stage = 2", //
			"endfunction", //
			"function ReadGlobalAfterSet takes nothing returns nothing", //
			"    set gInt = 5", //
			"    set result = gInt", //
			"    set stage = 2", //
			"endfunction", //
			"function ReadArrayElement takes nothing returns nothing", //
			"    set stage = 1", //
			"    set result = gArr[3]", //
			"    set stage = 2", //
			"endfunction", //
			"function ReadLocal takes nothing returns nothing", //
			"    local integer i", //
			"    set stage = 1", //
			"    set result = i", //
			"    set stage = 2", //
			"endfunction", //
			"function ReadLocalAfterSet takes nothing returns nothing", //
			"    local integer i", //
			"    set i = 4", //
			"    set result = i", //
			"    set stage = 2", //
			"endfunction", //
			"function ReadInitializedLocal takes nothing returns nothing", //
			"    local integer i = 6", //
			"    set result = i", //
			"    set stage = 2", //
			"endfunction", //
			"function Caller takes nothing returns nothing", //
			"    call ReadGlobalInt()", //
			"    set stage = 3", //
			"endfunction", //
			"");

	private static JassProgram run(final String function) throws Exception {
		final JassProgram program = new JassProgram();
		new SmashJassParser(new StringReader(SCRIPT)).scanAndParse("test.j", program);
		program.initialize();
		final JassThread thread = program.getGlobalScope().createThread(function, Collections.emptyList(),
				TriggerExecutionScope.EMPTY);
		program.getGlobalScope().runThreadUntilCompletion(thread);
		return program;
	}

	private static int global(final JassProgram program, final String name) {
		return program.getGlobalScope().getGlobal(name).visit(IntegerJassValueVisitor.getInstance());
	}

	@Test
	void readingAnUnsetGlobalStopsTheThread() throws Exception {
		for (final String function : new String[] { "ReadGlobalInt", "ReadGlobalString", "ReadGlobalBoolean" }) {
			final JassProgram program = run(function);
			assertEquals(1, global(program, "stage"), function);
			assertEquals(-1, global(program, "result"), function);
		}
	}

	@Test
	void readingAnUnsetLocalStopsTheThread() throws Exception {
		final JassProgram program = run("ReadLocal");
		assertEquals(1, global(program, "stage"));
		assertEquals(-1, global(program, "result"));
	}

	@Test
	void aSetVariableReads() throws Exception {
		for (final String function : new String[] { "ReadGlobalAfterSet", "ReadLocalAfterSet", "ReadInitializedLocal" }) {
			final JassProgram program = run(function);
			assertEquals(2, global(program, "stage"), function);
		}
		assertEquals(5, global(run("ReadGlobalAfterSet"), "result"));
		assertEquals(4, global(run("ReadLocalAfterSet"), "result"));
		assertEquals(6, global(run("ReadInitializedLocal"), "result"));
	}

	@Test
	void anUnsetArrayElementReadsAsZero() throws Exception {
		final JassProgram program = run("ReadArrayElement");
		assertEquals(2, global(program, "stage"));
		assertEquals(0, global(program, "result"));
	}

	@Test
	void theCallerOfAStoppedThreadFunctionStopsToo() throws Exception {
		// The read ends the whole thread, not only the function that read it.
		final JassProgram program = run("Caller");
		assertEquals(1, global(program, "stage"));
	}
}
